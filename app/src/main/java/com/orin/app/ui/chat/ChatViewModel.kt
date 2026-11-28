package com.orin.app.ui.chat

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orin.app.data.engine.AssistantToolSet
import com.orin.app.data.engine.InferenceEngine
import com.orin.app.data.engine.IntentActionManager
import com.orin.app.data.engine.PendingIntentAction
import com.orin.app.data.repository.ChatRepository
import com.orin.app.domain.model.ChatSession
import com.orin.app.domain.model.Message
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * State the UI layer exposes to [ChatScreen].
 */
data class ChatUiState(
    /** Currently streaming partial text (typewriter effect). Empty when idle. */
    val streamingText: String = "",
    /** True while the engine is generating — disables input. */
    val isGenerating: Boolean = false,
    /** Show "🧠 Based on inferred context" chip when memory tools were used. */
    val showMemoryChip: Boolean = false,
    /** Show "💾 Saved to memory" chip when rememberFact was called. */
    val showSavedChip: Boolean = false,
    /** Human-readable error string — shown as a snackbar-style banner. */
    val error: String? = null,
    /** True while the LiteRT-LM engine is loading from disk for the first time. */
    val engineLoading: Boolean = false,
    /** Set when the model file was not found at the expected path. */
    val modelMissing: Boolean = false,
    /** Action requested by the model awaiting user confirmation. */
    val pendingAction: PendingIntentAction? = null,
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val chatRepository: ChatRepository,
    private val inferenceEngine: InferenceEngine,
    private val assistantToolSet: AssistantToolSet,
    private val intentActionManager: IntentActionManager,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val sessionId: String = checkNotNull(savedStateHandle["sessionId"]) {
        "sessionId is required"
    }

    // ── Session metadata ──────────────────────────────────────────────────

    private val _session = MutableStateFlow<ChatSession?>(null)
    val session: StateFlow<ChatSession?> = _session.asStateFlow()

    // ── Message history (drives the full chat list) ───────────────────────

    val messages: StateFlow<List<Message>> = chatRepository.observeMessages(sessionId)
        .stateIn(
            scope          = viewModelScope,
            started        = SharingStarted.WhileSubscribed(5000),
            initialValue   = emptyList(),
        )

    // ── Streaming / UI state ──────────────────────────────────────────────

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    /** Reference to the running generation job so we can cancel it. */
    private var generationJob: Job? = null

    // ── Init ──────────────────────────────────────────────────────────────

    init {
        viewModelScope.launch {
            _session.value = chatRepository.getSession(sessionId)
        }
        viewModelScope.launch {
            intentActionManager.pendingActions.collect { action ->
                _uiState.value = _uiState.value.copy(pendingAction = action)
            }
        }
        ensureEngineReady()
    }

    private fun ensureEngineReady() {
        if (inferenceEngine.currentState() is InferenceEngine.EngineState.Ready) return

        if (!inferenceEngine.isModelPresent()) {
            _uiState.value = _uiState.value.copy(
                modelMissing = true,
                error = "Model file not found. Push it with:\n" +
                        "adb push <model.litertlm> ${inferenceEngine.expectedModelPath}"
            )
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(engineLoading = true, error = null)
            val success = inferenceEngine.initialize()
            _uiState.value = _uiState.value.copy(
                engineLoading = false,
                error = if (!success) "Engine failed to initialize. See Logcat for details." else null,
            )
        }
    }

    // ── Public actions ────────────────────────────────────────────────────

    fun sendMessage(content: String) {
        if (_uiState.value.isGenerating) return
        if (content.isBlank()) return
        if (_uiState.value.modelMissing) return

        if (inferenceEngine.currentState() !is InferenceEngine.EngineState.Ready) {
            _uiState.value = _uiState.value.copy(
                error = "Engine is still loading — please wait a moment."
            )
            return
        }

        generationJob = viewModelScope.launch {
            // 1. Persist user message
            chatRepository.appendMessage(
                sessionId = sessionId,
                role      = "user",
                content   = content,
            )

            // 2. Reset disclosure chips and begin streaming state
            _uiState.value = _uiState.value.copy(
                isGenerating   = true,
                streamingText  = "",
                showMemoryChip = false,
                showSavedChip  = false,
                error          = null,
            )

            // 3. Stream from the real LiteRT-LM engine
            val responseBuilder = StringBuilder()

            inferenceEngine.generateResponse(
                sessionId   = sessionId,
                userMessage = content,
                toolSet     = assistantToolSet,
            )
            .onCompletion { cause ->
                if (cause == null) {
                    // Normal completion — persist the full response
                    val fullResponse = responseBuilder.toString().trim()
                    if (fullResponse.isNotEmpty()) {
                        chatRepository.appendMessage(
                            sessionId = sessionId,
                            role      = "assistant",
                            content   = fullResponse,
                        )
                    }
                }
                _uiState.value = _uiState.value.copy(
                    isGenerating  = false,
                    streamingText = "",
                )
            }
            .collect { token ->
                responseBuilder.append(token)
                _uiState.value = _uiState.value.copy(
                    streamingText = responseBuilder.toString()
                )
            }
        }
    }

    /** Cancel the currently running generation (e.g. back navigation). */
    fun cancelGeneration() {
        generationJob?.cancel()
        _uiState.value = _uiState.value.copy(isGenerating = false, streamingText = "")
    }

    /** Clear a transient error banner. */
    fun dismissError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    /** Confirm an intent action. */
    fun confirmPendingAction(action: PendingIntentAction) {
        intentActionManager.executeAction(action)
        _uiState.value = _uiState.value.copy(pendingAction = null)
    }

    /** Dismiss a pending intent action. */
    fun dismissPendingAction() {
        _uiState.value = _uiState.value.copy(pendingAction = null)
    }

    override fun onCleared() {
        super.onCleared()
        inferenceEngine.releaseSession(sessionId)
    }
}
