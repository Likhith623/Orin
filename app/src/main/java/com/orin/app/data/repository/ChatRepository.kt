package com.orin.app.data.repository

import com.orin.app.data.db.dao.ChatDao
import com.orin.app.data.db.entity.ChatSessionEntity
import com.orin.app.data.db.entity.MessageEntity
import com.orin.app.domain.model.ChatSession
import com.orin.app.domain.model.Message
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for chat sessions and message history.
 *
 * Used by:
 *  - ChatViewModel (active session management, streaming messages)
 *  - HomeViewModel (session list for the Dashboard grid)
 *  - The LiteRT-LM inference engine (sliding window — SRS §5.5.1)
 *
 * SRS references: §5.5 (conversation management), §6.2 (schema).
 */
@Singleton
class ChatRepository @Inject constructor(
    private val chatDao: ChatDao,
) {

    // ── Sessions — Observation ────────────────────────────────────────────

    /** All sessions newest-first — drives the Home Dashboard card grid. */
    fun observeAllSessions(): Flow<List<ChatSession>> =
        chatDao.observeAllSessions().map { list -> list.map { it.toDomain() } }

    // ── Sessions — One-Shot ───────────────────────────────────────────────

    suspend fun getSession(sessionId: String): ChatSession? =
        chatDao.getSession(sessionId)?.toDomain()

    // ── Sessions — Writes ─────────────────────────────────────────────────

    /**
     * Create a new chat session. Returns its UUID string.
     * Title is null initially and set after the first assistant turn.
     */
    suspend fun createSession(): String {
        val id  = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        chatDao.insertSession(
            ChatSessionEntity(
                id        = id,
                title     = null,
                preview   = null,
                createdAt = now,
                updatedAt = now,
            )
        )
        return id
    }

    suspend fun updateSessionTitle(sessionId: String, title: String) {
        val session = chatDao.getSession(sessionId) ?: return
        chatDao.updateSession(session.copy(title = title))
    }

    suspend fun deleteSession(sessionId: String) {
        chatDao.deleteSession(sessionId)
    }

    // ── Messages — Observation ────────────────────────────────────────────

    /** Live stream of messages for the Chat Screen list. */
    fun observeMessages(sessionId: String): Flow<List<Message>> =
        chatDao.observeMessages(sessionId).map { list -> list.map { it.toDomain() } }

    // ── Messages — One-Shot (for sliding window context) ──────────────────

    /**
     * Returns the last [limit] messages for a session in chronological order.
     * Used by the LiteRT-LM engine to build the prompt context window
     * (SRS §5.5.1 — default sliding window of 20 turns).
     */
    suspend fun getContextWindow(sessionId: String, limit: Int = 20): List<Message> =
        chatDao.getLastMessages(sessionId, limit)
            .reversed() // DAO returns DESC; reverse to get ASC for prompt
            .map { it.toDomain() }

    // ── Messages — Writes ─────────────────────────────────────────────────

    /**
     * Append a message to a session. Updates the session's preview and
     * updatedAt timestamp atomically.
     */
    suspend fun appendMessage(
        sessionId: String,
        role: String,
        content: String,
        toolCalls: String? = null,
    ): String {
        val messageId = UUID.randomUUID().toString()
        val now       = System.currentTimeMillis()

        chatDao.insertMessage(
            MessageEntity(
                id        = messageId,
                sessionId = sessionId,
                role      = role,
                content   = content,
                toolCalls = toolCalls,
                timestamp = now,
            )
        )

        // Keep session preview and updatedAt in sync
        chatDao.updateSessionMeta(
            sessionId = sessionId,
            preview   = content.take(120),
            updatedAt = now,
        )
        return messageId
    }

    /**
     * Mark all messages older than [beforeTimestamp] as summarized.
     * Called after the sliding window compression produces a system summary.
     * (SRS §5.5.1)
     */
    suspend fun markMessagesAsSummarized(sessionId: String, beforeTimestamp: Long) {
        chatDao.markSummarized(sessionId, beforeTimestamp)
    }

    suspend fun deleteMessage(messageId: String) {
        chatDao.deleteMessage(messageId)
    }

    // ── Mapping helpers ───────────────────────────────────────────────────

    private fun ChatSessionEntity.toDomain() = ChatSession(
        id           = id,
        title        = title,
        preview      = preview,
        createdAt    = createdAt,
        updatedAt    = updatedAt,
        messageCount = messageCount,
    )

    private fun MessageEntity.toDomain() = Message(
        id          = id,
        sessionId   = sessionId,
        role        = role,
        content     = content,
        toolCalls   = toolCalls,
        timestamp   = timestamp,
        isSummarized = isSummarized,
    )
}
