package com.orin.app.notification

import android.content.Context
import android.content.Intent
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
 * WorkManager worker for charging-gated batch extraction — SRS §5.4.7.
 *
 * Runs only when the device is charging (constraint set in WorkModule).
 * Starts [ExtractionForegroundService] to do the actual heavy work.
 * Uses a Foreground Service (not a plain Worker) to avoid execution-time kills mid-batch.
 *
 * Engine contention: Checks whether a chat generation is in-flight via InferenceEngine
 * before starting the service.
 *
 * Backlog safety valve: if worthy backlog > THRESHOLD even without charging,
 * we still trigger a capped batch to prevent unbounded growth.
 */
@HiltWorker
class ExtractionWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val stagingDao: RawMessageStagingDao,
    private val inferenceEngine: InferenceEngine,
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "ExtractionWorker"
        const val WORK_NAME = "orin_extraction_worker"
        private const val BACKLOG_THRESHOLD = 500
    }

    override suspend fun doWork(): Result {
        return try {
            val backlogSize = stagingDao.getExtractionBacklogSize()
            Log.d(TAG, "ExtractionWorker triggered. Worthy backlog: $backlogSize")

            if (backlogSize == 0) {
                Log.d(TAG, "No worthy messages to extract.")
                return Result.success()
            }

            if (inferenceEngine.hasActiveSessions()) {
                Log.d(TAG, "Engine contention: Active chat in progress. Rescheduling extraction.")
                return Result.retry()
            }

            // Start the foreground service to process the batch (Lane 1)
            val serviceIntent = ExtractionForegroundService.startIntent(context, manual = false, lane = 1)
            ContextCompat.startForegroundService(context, serviceIntent)

            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "ExtractionWorker failed", e)
            Result.retry()
        }
    }
}
