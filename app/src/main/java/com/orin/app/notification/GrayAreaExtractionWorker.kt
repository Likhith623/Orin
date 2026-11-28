package com.orin.app.notification

import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.orin.app.data.db.dao.RawMessageStagingDao
import com.orin.app.data.engine.InferenceEngine
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * WorkManager worker for charging AND idle-gated gray area extraction — SRS §5.4.7.
 *
 * Runs on a slower cadence than the primary ExtractionWorker, or when the backlog is high.
 * Triggers [ExtractionForegroundService] with EXTRA_LANE = 2 to process ambiguous messages.
 */
@HiltWorker
class GrayAreaExtractionWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val stagingDao: RawMessageStagingDao,
    private val inferenceEngine: InferenceEngine,
    private val prefs: com.orin.app.data.datastore.OrinPreferencesDataStore,
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "GrayAreaWorker"
        const val WORK_NAME = "orin_gray_area_worker"
        private const val BACKLOG_THRESHOLD = 300
    }

    override suspend fun doWork(): Result {
        return try {
            val backlogSize = stagingDao.getGrayAreaBacklogSize()
            Log.d(TAG, "GrayAreaExtractionWorker triggered. Gray area backlog: $backlogSize")

            if (backlogSize == 0) {
                Log.d(TAG, "No gray area messages to extract.")
                return Result.success()
            }

            if (inferenceEngine.hasActiveSessions()) {
                Log.d(TAG, "Engine contention: Active chat in progress. Rescheduling extraction.")
                return Result.retry()
            }

            // Record the sync timestamp before starting the batch so the 7-day
            // gate resets immediately, even if the batch takes a few minutes.
            prefs.setLastGrayAreaSyncAt(System.currentTimeMillis())

            // Start the foreground service to process the batch (Lane 2)
            val serviceIntent = ExtractionForegroundService.startIntent(context, manual = false, lane = 2)
            ContextCompat.startForegroundService(context, serviceIntent)

            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "GrayAreaExtractionWorker failed", e)
            Result.retry()
        }
    }
}
