package com.orin.app.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.orin.app.R
import com.orin.app.data.db.dao.RawMessageStagingDao
import com.orin.app.data.engine.InferenceEngine
import com.orin.app.data.repository.MemoryRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject

/**
 * Foreground Service for batch fact extraction — SRS §5.4.7.
 *
 * Triggered by [ExtractionWorker] during charging windows, or manually via
 * the Settings "Sync Now" button.
 *
 * Pipeline per message:
 *  1. Check engine contention — reschedule if a chat session is active.
 *  2. Open a dedicated no-tool Conversation on the shared LiteRT-LM engine.
 *  3. For each worthy staged message, build an extraction prompt via [ExtractionPromptBuilder].
 *  4. Collect streamed tokens into a full response string.
 *  5. Parse with [ExtractionResultParser] → List<ExtractedFact>.
 *  6. Resolve person nodes → write to [MemoryRepository.saveAttribute].
 *  7. Mark staged row as processed.
 *  8. Release conversation, stopSelf.
 */
@AndroidEntryPoint
class ExtractionForegroundService : Service() {

    @Inject lateinit var stagingDao: RawMessageStagingDao
    @Inject lateinit var inferenceEngine: InferenceEngine
    @Inject lateinit var memoryRepository: MemoryRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // LiteRT-LM crashes if multiple inferences run concurrently.
    private val extractionMutex = Mutex()

    companion object {
        private const val TAG              = "ExtractionService"
        private const val CHANNEL_ID       = "orin_extraction"
        private const val NOTIFICATION_ID  = 1001
        /** Max messages per manual Sync Now run (battery guard). */
        const val EXTRA_MANUAL            = "manual_sync"
        const val EXTRA_LANE              = "extraction_lane"
        private const val MANUAL_BATCH_CAP = 20
        /** Charging-window batch cap. */
        private const val AUTO_BATCH_CAP   = 50

        fun startIntent(context: Context, manual: Boolean = false, lane: Int = 1) =
            Intent(context, ExtractionForegroundService::class.java)
                .putExtra(EXTRA_MANUAL, manual)
                .putExtra(EXTRA_LANE, lane)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val isManual = intent?.getBooleanExtra(EXTRA_MANUAL, false) ?: false
        val lane = intent?.getIntExtra(EXTRA_LANE, 1) ?: 1
        scope.launch {
            try {
                extractionMutex.withLock {
                    runExtraction(isManual, lane)
                }
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    // ── Core extraction pipeline ──────────────────────────────────────────────

    private suspend fun runExtraction(isManual: Boolean, lane: Int) {
        val backlogSize = if (lane == 1) stagingDao.getExtractionBacklogSize() else stagingDao.getGrayAreaBacklogSize()
        Log.d(TAG, "Extraction started [manual=$isManual, lane=$lane]. Backlog: $backlogSize")
        if (backlogSize == 0) return

        // ── 1. Engine contention guard ────────────────────────────────────────
        if (inferenceEngine.hasActiveSessions()) {
            Log.d(TAG, "Engine contention: Active session in progress. Aborting extraction batch.")
            return
        }
        val state = inferenceEngine.currentState()
        if (state !is InferenceEngine.EngineState.Ready) {
            // Engine not loaded yet — initialize it
            val modelPath = inferenceEngine.expectedModelPath
            if (!inferenceEngine.isModelPresent(modelPath)) {
                Log.w(TAG, "LiteRT-LM model not present at $modelPath — skipping extraction")
                return
            }
            val ok = inferenceEngine.initialize(modelPath)
            if (!ok) {
                Log.e(TAG, "Engine failed to initialize — aborting extraction batch")
                return
            }
        }

        // ── 2. Batch selection ────────────────────────────────────────────────
        val cap = if (isManual) MANUAL_BATCH_CAP else AUTO_BATCH_CAP
        val messages = if (lane == 1) stagingDao.getWorthyPendingExtraction().take(cap) else stagingDao.getGrayAreaPendingExtraction().take(cap)
        Log.d(TAG, "Processing ${messages.size} messages from lane $lane (cap=$cap)")

        // ── 3. Open dedicated no-tool extraction conversation ─────────────────
        val extractionSessionId = "extraction_${UUID.randomUUID()}"

        try {
            for (msg in messages) {
                try {
                    processMessage(
                        sessionId  = extractionSessionId,
                        stagingId  = msg.id,
                        senderName = msg.senderName,
                        msgText    = msg.messageText,
                        direction  = msg.direction,
                        lane       = lane,
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to process id=${msg.id}", e)
                    // Leave as unprocessed → retried next cycle
                }
            }
        } finally {
            // ── 4. Release extraction conversation to free context memory ─────
            inferenceEngine.releaseSession(extractionSessionId)
            Log.d(TAG, "Extraction batch complete.")
        }
    }

    private suspend fun processMessage(
        sessionId: String,
        stagingId: Long,
        senderName: String,
        msgText: String,
        direction: String,
        lane: Int,
    ) {
        // Build prompt
        val prompt = ExtractionPromptBuilder.build(senderName, msgText, lane)

        // Collect streaming tokens into a single response string
        val responseBuilder = StringBuilder()
        inferenceEngine.generateResponse(
            sessionId   = sessionId,
            userMessage = prompt,
            toolSet     = null,   // no tools — pure JSON extraction mode
        ).collect { chunk -> responseBuilder.append(chunk) }

        val rawResponse = responseBuilder.toString()
        Log.d(TAG, "Raw extraction response (id=$stagingId): ${rawResponse.take(200)}")

        // Parse facts
        val facts = ExtractionResultParser.parse(rawResponse, senderName)
        Log.d(TAG, "Parsed ${facts.size} facts from id=$stagingId")

        // Persist each fact
        for (fact in facts) {
            val personId = resolvePersonId(fact.person, senderName, direction)
            memoryRepository.saveAttribute(
                personId      = personId,
                category      = fact.category,
                text          = fact.fact,
                sourceMessage = msgText,
                sourceApp     = "WhatsApp",
                direction     = direction,
                confidence    = 0.85f,
            )
            Log.d(TAG, "Saved: [${fact.category}] '${fact.fact}' → person=$personId")
        }

        // Mark staged row as fully processed
        stagingDao.markProcessed(stagingId)
    }

    /**
     * Resolve [personName] to a person ID in the database.
     * - "sender" / sender's name → resolve or create via [MemoryRepository.resolvePerson]
     * - Named third party → resolve or insert new
     */
    private suspend fun resolvePersonId(personName: String, senderName: String, direction: String): Long {
        if (personName.equals("sender", ignoreCase = true) || personName.equals(senderName, ignoreCase = true) || personName.equals("me", ignoreCase = true)) {
            if (direction == "SENT") {
                return memoryRepository.getSelf()?.id ?: throw IllegalStateException("Self node missing")
            } else {
                val existing = memoryRepository.resolvePerson(senderName)
                if (existing != null) return existing.id
                return memoryRepository.insertPerson(displayName = senderName, isSelf = false)
            }
        }

        // Try existing person node for third party
        val existing = memoryRepository.resolvePerson(personName)
        if (existing != null) return existing.id

        // Insert new person node
        return memoryRepository.insertPerson(
            displayName = personName,
            isSelf      = false,
        )
    }

    // ── Notification ──────────────────────────────────────────────────────────

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Orin Memory Sync",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Orin is learning from your messages in the background."
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Orin is learning")
            .setContentText("Processing messages in the background…")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
}
