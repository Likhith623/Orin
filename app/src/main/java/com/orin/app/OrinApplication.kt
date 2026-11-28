package com.orin.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.orin.app.data.repository.MemoryRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Orin application entry point.
 * @HiltAndroidApp triggers Hilt's code generation and sets up the
 * application-level dependency container.
 *
 * Implements [Configuration.Provider] to wire Hilt's [HiltWorkerFactory]
 * into WorkManager so injected workers (@HiltWorker) can resolve their dependencies.
 */
@HiltAndroidApp
class OrinApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var memoryRepository: MemoryRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // One-time cleanup: merge any duplicate self/"Me" nodes created by the
        // earlier bug where insertPerson(isSelf=true) was called repeatedly.
        // This is idempotent — safe to call on every launch.
        appScope.launch {
            memoryRepository.consolidateSelfNodes()
        }
    }
}
