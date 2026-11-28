package com.orin.app.notification

import android.util.Log
import com.orin.app.data.db.dao.RawMessageStagingDao
import com.orin.app.data.db.entity.RawMessageStagingEntity
import com.orin.app.data.datastore.OrinPreferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ingestion pipeline — SRS §5.4.
 *
 * Responsible for:
 *  1. Blocklist check (before any storage)
 *  2. Deduplication within a 5-second window
 *  3. Writing to [RawMessageStagingDao]
 */
@Singleton
class NotificationIngestionPipeline @Inject constructor(
    private val stagingDao: RawMessageStagingDao,
    private val peopleDao: com.orin.app.data.db.dao.PeopleDao,
    private val prefs: OrinPreferencesDataStore,
) {
    companion object {
        private const val TAG = "IngestionPipeline"
        private const val DEDUP_WINDOW_MS = 5_000L
    }

    /** A long-lived scope for pipeline coroutines — attached to the process lifetime. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Check if a contact is on the blocklist.
     * Must be called before [stageRawMessage].
     */
    suspend fun isBlocked(contactName: String): Boolean {
        return peopleDao.isContactBlocked(contactName) > 0
    }

    /**
     * Stage a raw message for triage and eventual extraction.
     * Performs deduplication and inserts into [raw_message_staging].
     */
    fun stageRawMessage(
        contactName: String,
        messageText: String,
        sourceApp: String,
        timestamp: Long,
    ) {
        scope.launch {
            // Dedup: ignore if same sender + text within 5 s
            val windowStart = timestamp - DEDUP_WINDOW_MS
            val duplicateCount = stagingDao.countDuplicatesInWindow(
                senderName  = contactName,
                messageText = messageText,
                windowStart = windowStart,
            )
            if (duplicateCount > 0) {
                Log.d(TAG, "Skipping duplicate notification from $contactName")
                return@launch
            }

            val entity = RawMessageStagingEntity(
                senderName  = contactName,
                messageText = messageText,
                sourceApp   = sourceApp,
                timestamp   = timestamp,
                createdAt   = System.currentTimeMillis(),
            )
            val id = stagingDao.insert(entity)
            Log.d(TAG, "Staged message id=$id from $contactName")
        }
    }
}
