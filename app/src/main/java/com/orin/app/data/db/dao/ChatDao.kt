package com.orin.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.orin.app.data.db.entity.ChatSessionEntity
import com.orin.app.data.db.entity.MessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {

    // ── Sessions ──────────────────────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: ChatSessionEntity)

    @Update
    suspend fun updateSession(session: ChatSessionEntity)

    /** All sessions, newest first — displayed as cards on Home Dashboard. */
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeAllSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE id = :sessionId")
    suspend fun getSession(sessionId: String): ChatSessionEntity?

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    // ── Messages ──────────────────────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMessage(message: MessageEntity)

    /** All messages for a session in chronological order. */
    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun observeMessages(sessionId: String): Flow<List<MessageEntity>>

    /**
     * Last N messages for a session (sliding window — SRS §5.5.1).
     * Returns them in descending order; caller reverses as needed.
     */
    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getLastMessages(sessionId: String, limit: Int = 20): List<MessageEntity>

    /** Mark older messages as summarized after sliding window compression. */
    @Query("UPDATE messages SET isSummarized = 1 WHERE sessionId = :sessionId AND timestamp < :beforeTimestamp")
    suspend fun markSummarized(sessionId: String, beforeTimestamp: Long)

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)

    /** Update session metadata after each new message (preview, count, updatedAt). */
    @Query("""
        UPDATE chat_sessions 
        SET preview = :preview, messageCount = messageCount + 1, updatedAt = :updatedAt 
        WHERE id = :sessionId
    """)
    suspend fun updateSessionMeta(sessionId: String, preview: String, updatedAt: Long)
}
