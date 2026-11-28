package com.orin.app.domain.model

data class ChatSession(
    val id: String,
    val title: String?,
    val preview: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val messageCount: Int = 0,
)
