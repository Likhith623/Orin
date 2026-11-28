package com.orin.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A single message within a chat session.
 * The [toolCalls] column holds a JSON blob of any LiteRT-LM ToolSet invocations
 * made during this turn (for the 🧠 / 💾 disclosure chips in the UI).
 *
 * Schema: SRS §6.2
 */
@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity        = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns  = ["sessionId"],
            onDelete      = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class MessageEntity(
    @PrimaryKey
    val id: String,                   // UUID

    val sessionId: String,

    /**
     * Message author.
     * Allowed values: "user" | "assistant" | "system"
     */
    val role: String,

    val content: String,

    /**
     * JSON-encoded list of tool calls made in this turn.
     * Null when no tools were invoked.
     * Example: [{"tool":"searchMemory","person":"mom","query":"food preferences"}]
     */
    val toolCalls: String? = null,

    val timestamp: Long,

    /**
     * True if this message was condensed into a session summary
     * (sliding window compression — SRS §5.5.1).
     */
    val isSummarized: Boolean = false,
)
