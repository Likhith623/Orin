package com.orin.app.di

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.orin.app.notification.EmbeddingTriageWorker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object WorkModule {

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)

    /**
     * Enqueues the periodic embedding triage job.
     *
     * EmbeddingTriageWorker is lightweight (~190 MB model) and runs independently
     * of charging state to ensure incoming messages are always classified promptly.
     * Runs every 5 hours.
     *
     * Call this from OnboardingViewModel after onboarding completes.
     */
    fun scheduleTriageWork(workManager: WorkManager) {
        val triageRequest = PeriodicWorkRequestBuilder<EmbeddingTriageWorker>(
            repeatInterval = 5,
            repeatIntervalTimeUnit = TimeUnit.HOURS,
        ).build()

        workManager.enqueueUniquePeriodicWork(
            EmbeddingTriageWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            triageRequest,
        )
    }
}
