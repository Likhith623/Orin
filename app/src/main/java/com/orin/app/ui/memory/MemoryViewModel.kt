package com.orin.app.ui.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.orin.app.domain.model.Person
import com.orin.app.data.repository.MemoryRepository
import com.orin.app.notification.ExtractionWorker
import com.orin.app.notification.GrayAreaExtractionWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MemoryViewModel @Inject constructor(
    private val memoryRepository: MemoryRepository,
    private val workManager: WorkManager,
) : ViewModel() {

    val activePeople: StateFlow<List<Person>> = memoryRepository.observePeople()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun blockPerson(personId: Long) {
        viewModelScope.launch {
            memoryRepository.blockPerson(personId)
        }
    }

    /** Manually runs both extraction lanes instantly, ignoring the charging constraint. */
    fun forceSync() {
        workManager.enqueueUniqueWork(
            ExtractionWorker.WORK_NAME,
            ExistingWorkPolicy.REPLACE, // Replace in case a constrained one is pending
            OneTimeWorkRequestBuilder<ExtractionWorker>().build()
        )
        workManager.enqueueUniqueWork(
            GrayAreaExtractionWorker.WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<GrayAreaExtractionWorker>().build()
        )
    }
}
