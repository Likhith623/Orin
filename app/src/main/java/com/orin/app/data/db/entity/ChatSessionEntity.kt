package com.orin.app.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A single chat session between the user and Orin.
 * Sessions are displayed as cards on the Home Dashboard.
 *
 * Schema: SRS §6.2
 */
@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey
    val id: String,                   // UUID

    /** Auto-generated from first user message, or user-renamed. */
    val title: String? = null,

    /** Last message snippet — shown on the dashboard card. */
    val preview: String? = null,

    val createdAt: Long,
    val updatedAt: Long,

    val messageCount: Int = 0,
)
