package com.orin.app.domain.model

data class Message(
    val id: String,
    val sessionId: String,
    val role: String,         // "user" | "assistant" | "system"
    val content: String,
    val toolCalls: String? = null,   // JSON blob
    val timestamp: Long,
    val isSummarized: Boolean = false,
)
