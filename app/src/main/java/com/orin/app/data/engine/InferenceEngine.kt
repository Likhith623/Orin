package com.orin.app.data.engine

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.tool    // top-level function from Tool.kt
import com.google.ai.edge.litertlm.Conversation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "InferenceEngine"

/** System prompt — defines Orin's persona and memory-tool behaviour (SRS §5.1.3). */
private const val SYSTEM_PROMPT = """You are Orin, a private AI assistant running entirely on this device.
You have access to the user's personal memory graph via tools.
Always prioritize personal context when the query involves people the user knows.
Be warm, concise, and contextually aware. Never reveal raw memory data — 
synthesize it naturally into your response.
If the user states something important about themselves or someone they know 
(a preference, a fact, a plan, an opinion), call rememberFact proactively — 
do not wait for the user to ask you to save it."""

/**
 * Manages the LiteRT-LM [Engine] and per-session [Conversation] lifecycle.
 *
 * - Engine is lazy-initialized on first use via [initialize].
 * - Each chat session gets its own [Conversation] (keyed by sessionId).
 * - [generateResponse] wraps [Conversation.sendMessageAsync] as a [Flow<String>]
 *   so the UI renders tokens as they arrive (typewriter effect, SRS §5.1.4).
 */
@Singleton
class InferenceEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    sealed interface EngineState {
        data object Uninitialized : EngineState
        data object Loading : EngineState
        data class Ready(val engine: Engine) : EngineState
        data class Error(val message: String) : EngineState
    }

    @Volatile private var state: EngineState = EngineState.Uninitialized

    private val conversations = mutableMapOf<String, Conversation>()

    /** Expected model path — push via: adb push <model.litertlm> <this path> */
    val expectedModelPath: String
        get() = File(context.filesDir, "gemma.litertlm").absolutePath

    fun isModelPresent(modelPath: String = expectedModelPath): Boolean =
        File(modelPath).exists()

    fun currentState(): EngineState = state

    /** Check if there are any active conversation sessions (used for contention guarding). */
    fun hasActiveSessions(): Boolean = conversations.isNotEmpty()

    /**
     * Initialize the engine from [modelPath] using the NPU→GPU→CPU fallback chain.
     * Returns true when ready, false on any failure.
     */
    suspend fun initialize(modelPath: String = expectedModelPath): Boolean {
        if (state is EngineState.Ready) return true
        if (state is EngineState.Loading) return false

        state = EngineState.Loading
        return withContext(Dispatchers.IO) {
            runCatching {
                val engine = InferenceEngineFactory.create(
                    modelPath        = modelPath,
                    nativeLibraryDir = context.applicationInfo.nativeLibraryDir,
                )
                state = EngineState.Ready(engine)
                Log.i(TAG, "LiteRT-LM ready. Model: $modelPath")
                true
            }.getOrElse { e ->
                val msg = e.message ?: "Unknown initialization error"
                Log.e(TAG, "Engine init failed: $msg", e)
                state = EngineState.Error(msg)
                false
            }
        }
    }

    /**
     * Obtain (or create) the [Conversation] for the given [sessionId].
     *
     * The system prompt is provided via [ConversationConfig.systemInstruction].
     * Tools are registered via the top-level [ToolKt.tool] function which wraps
     * a [ToolSet]-implementing class into a [ToolProvider].
     */
    private fun getOrCreateConversation(
        engine: Engine,
        sessionId: String,
        toolSet: AssistantToolSet?,
    ): Conversation {
        return conversations.getOrPut(sessionId) {
            val tools = if (toolSet != null) {
                // tool() is a top-level Kotlin function in Tool.kt that wraps ToolSet → ToolProvider
                listOf(tool(toolSet))
            } else {
                emptyList<com.google.ai.edge.litertlm.ToolProvider>()
            }

            val config = ConversationConfig(
                systemInstruction = Contents.of(SYSTEM_PROMPT),
                tools             = tools,
            )
            val convo = engine.createConversation(config)
            Log.d(TAG, "Created Conversation for session $sessionId (tools: ${toolSet != null})")
            convo
        }
    }

    /**
     * Generate a streaming response for [userMessage] in the given [sessionId].
     * Emits partial text strings (one per token chunk) for the typewriter effect.
     *
     * @param toolSet If non-null, memory tools are available to the model.
     */
    fun generateResponse(
        sessionId: String,
        userMessage: String,
        toolSet: AssistantToolSet? = null,
    ): Flow<String> {
        val engine = (state as? EngineState.Ready)?.engine
            ?: error("Engine not ready — call initialize() first")

        val conversation = getOrCreateConversation(engine, sessionId, toolSet)

        // Message.Companion.user(String) is the correct factory method
        val userMsg = Message.user(userMessage)

        // sendMessageAsync(Message) returns Flow<Message> — each emission is a partial token chunk
        return conversation.sendMessageAsync(userMsg)
            .map { msg ->
                // Extract text from all Text content parts in the streamed message chunk
                msg.contents.contents
                    .filterIsInstance<Content.Text>()
                    .joinToString("") { it.text }
            }
            .flowOn(Dispatchers.IO)
    }

    /** Drop a session's conversation to free context window memory. */
    fun releaseSession(sessionId: String) {
        conversations.remove(sessionId)?.let {
            runCatching { it.close() }
            Log.d(TAG, "Released Conversation for session $sessionId")
        }
    }
}
