package com.orin.app.notification

import android.content.Context
import android.os.BatteryManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.orin.app.data.datastore.OrinPreferencesDataStore
import com.orin.app.data.db.dao.RawMessageStagingDao
import com.orin.app.data.engine.EmbeddingEngine
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * EmbeddingGemma triage filter — SRS §5.4.5.
 *
 * For each unprocessed staged message:
 *  1. Embed the message text via bge-small ONNX model.
 *  2. Compare cosine similarity against precomputed junk and worthy reference embeddings.
 *  3. Route into Lane 0 (Discard), Lane 1 (Worthy), or Lane 2 (Gray Area).
 *
 * After triage, checks if the device is currently charging via BatteryManager.
 * If charging:
 *   - Lane 1: immediately enqueues ExtractionWorker.
 *   - Lane 2: enqueues GrayAreaExtractionWorker only if 7 days have elapsed
 *     since the last gray area sync (tracked in DataStore).
 *
 * This replaces the unreliable BroadcastReceiver approach for charger detection.
 */
@HiltWorker
class EmbeddingTriageWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val stagingDao: RawMessageStagingDao,
    private val embeddingEngine: EmbeddingEngine,
    private val prefs: OrinPreferencesDataStore,
    private val workManager: WorkManager,
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "EmbeddingTriageWorker"
        const val WORK_NAME = "orin_embedding_triage"
        private val GRAY_AREA_GATE_MS = TimeUnit.DAYS.toMillis(7)
    }

    override suspend fun doWork(): Result {
        return try {
            // ── 1. Triage ─────────────────────────────────────────────────────
            embeddingEngine.initialize()

            val pendingMessages = stagingDao.getPendingTriage()
            Log.d(TAG, "Triaging ${pendingMessages.size} messages with EmbeddingGemma")

            for (msg in pendingMessages) {
                val (lane, reason) = classifyMessage(msg.messageText)
                when (lane) {
                    1 -> {
                        stagingDao.markWorthy(msg.id)
                        Log.d(TAG, "Worthy  id=${msg.id} sender=${msg.senderName} reason=[$reason]")
                    }
                    2 -> {
                        stagingDao.markGrayArea(msg.id)
                        Log.d(TAG, "GrayArea id=${msg.id} sender=${msg.senderName} reason=[$reason]")
                    }
                    else -> {
                        stagingDao.markDiscarded(msg.id)
                        Log.d(TAG, "Discarded id=${msg.id} reason=[$reason]")
                    }
                }
            }

            // ── 2. Enqueue extraction (Requires Charging constraint) ───
            enqueueExtractionOnCharge()

            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Triage failed", e)
            Result.retry()
        }
    }

    /**
     * Enqueues the Extraction workers with a Strict Charging constraint.
     * This registers with Android's OS JobScheduler — the exact millisecond the user 
     * plugs the phone in, JobScheduler will wake up our app and execute these workers.
     */
    private suspend fun enqueueExtractionOnCharge() {
        val chargingConstraint = Constraints.Builder()
            .setRequiresCharging(true)
            .build()

        // Lane 1: enqueue every time triage runs
        val extractionRequest = OneTimeWorkRequestBuilder<ExtractionWorker>()
            .setConstraints(chargingConstraint)
            .build()
            
        workManager.enqueueUniqueWork(
            ExtractionWorker.WORK_NAME,
            ExistingWorkPolicy.KEEP,
            extractionRequest,
        )
        Log.d(TAG, "Lane 1: ExtractionWorker enqueued (waiting for charger connection).")

        // Lane 2: only enqueue if 7-day gate is open
        val lastSyncAt = prefs.lastGrayAreaSyncAt.first()
        val now = System.currentTimeMillis()

        when {
            lastSyncAt == 0L -> {
                Log.d(TAG, "Lane 2: Never synced before — skipping. Will sync after first 7 days.")
            }
            now - lastSyncAt >= GRAY_AREA_GATE_MS -> {
                val daysSince = TimeUnit.MILLISECONDS.toDays(now - lastSyncAt)
                Log.d(TAG, "Lane 2: Gate open ($daysSince days since last sync). Enqueueing GrayAreaExtractionWorker.")
                
                val grayAreaRequest = OneTimeWorkRequestBuilder<GrayAreaExtractionWorker>()
                    .setConstraints(chargingConstraint)
                    .build()
                    
                workManager.enqueueUniqueWork(
                    GrayAreaExtractionWorker.WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    grayAreaRequest,
                )
            }
            else -> {
                val daysSince = TimeUnit.MILLISECONDS.toDays(now - lastSyncAt)
                Log.d(TAG, "Lane 2: Gate closed ($daysSince / 7 days elapsed). Skipping.")
            }
        }
    }

    /**
     * Embed [text] and compare against the memory-worthy and junk reference embeddings.
     * Returns Pair(Lane, reasonText) where Lane: 0=Discard, 1=Worthy, 2=Gray Area.
     */
    private suspend fun classifyMessage(text: String): Pair<Int, String> {
        val cleaned = text.trim()

        // 1. Trivial length check
        if (cleaned.length < 5) return Pair(0, "trivial_length")

        // 2. Trivial word check
        val trivial = setOf("ok", "okay", "yes", "no", "sure", "👍", "🙂", "thanks",
            "thank you", "haha", "lol", "nice", "great", "cool", "k", "hmm")
        if (cleaned.lowercase() in trivial) return Pair(0, "trivial_word")

        // 3. Noise / Spam / System message pre-filter
        if (isNoise(cleaned)) return Pair(0, "noise_prefilter")

        // 4. Embedding-based classification
        val embedding = embeddingEngine.embed(cleaned)
        if (embedding != null) {
            val (spamMatch, spamScore) = embeddingEngine.isSpam(embedding, 0.70f)
            if (spamMatch) return Pair(0, "embedding_spam (score: $spamScore)")

            val (worthyMatch, worthyScore) = embeddingEngine.isWorthy(embedding, 0.65f)
            if (worthyMatch) return Pair(1, "embedding_worthy (score: $worthyScore)")

            return Pair(2, "embedding_gray_area (spam_score: $spamScore, worthy_score: $worthyScore)")
        }

        // 5. Fallback heuristic if embedding failed
        val heuristicPass = heuristicIsWorthy(cleaned)
        return Pair(if (heuristicPass) 1 else 0, if (heuristicPass) "heuristic_pass" else "heuristic_fail")
    }

    /** Hardcoded rules to immediately drop spam, OTPs, and system messages. */
    private fun isNoise(text: String): Boolean {
        val lower = text.lowercase()

        if (lower.contains("otp") || lower.contains("do not share")) return true
        if (lower.contains("expires in") || lower.contains("verification code")) return true
        if (lower.contains("debited") || lower.contains("credited")) return true
        if (lower.contains("upi ref") || lower.contains("upi id")) return true
        if (lower.contains("account ending") || lower.contains("transaction") || lower.contains("txn")) return true
        if (lower.contains("out for delivery") || lower.contains("has been shipped") || lower.contains("order #")) return true
        if (lower.contains("% off") || lower.contains("sale alert") || lower.contains("shop now")) return true
        if (lower.contains("reply stop") || lower.contains("unsubscribe")) return true
        if (lower.contains("your ola") || lower.contains("your uber")) return true
        if (lower.contains("your swiggy") || lower.contains("your zomato")) return true
        if (lower.contains("joined using this group")) return true
        if (lower.contains("end-to-end encrypt")) return true
        if (lower.contains("this message was deleted")) return true
        if (lower.contains("checking for new messages")) return true

        return false
    }

    /** Multi-signal heuristic fallback (used only if EmbeddingEngine fails). */
    private fun heuristicIsWorthy(text: String): Boolean {
        val lower = text.lowercase()
        var score = 0

        if (text.length >= 15)                                    score += 20
        if (text.split("\\s+".toRegex()).size >= 5)               score += 10
        if (lower.contains("i am") || lower.contains("i'm"))      score += 15
        if (lower.contains("my "))                                score += 15
        if (lower.contains("i work") || lower.contains("i live")) score += 20
        if (lower.contains("birthday") || lower.contains("anniversary")) score += 20
        if (lower.contains("allergic") || lower.contains("prefer")) score += 20
        if (lower.contains("graduated") || lower.contains("promoted")) score += 20

        return score >= 40
    }
}
