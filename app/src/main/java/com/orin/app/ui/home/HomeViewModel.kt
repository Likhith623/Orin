package com.orin.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orin.app.domain.model.Attribute
import com.orin.app.domain.model.ChatSession
import com.orin.app.data.repository.ChatRepository
import com.orin.app.data.repository.MemoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val chatRepository: ChatRepository,
    private val memoryRepository: MemoryRepository,
) : ViewModel() {

    val sessions: StateFlow<List<ChatSession>> = chatRepository.observeAllSessions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
        
    val recentAttributes: StateFlow<List<Attribute>> = memoryRepository.observeRecentAttributes(limit = 3)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
        
    fun startNewSession(onSessionCreated: (String) -> Unit) {
        viewModelScope.launch {
            val sessionId = chatRepository.createSession()
            onSessionCreated(sessionId)
        }
    }
}
