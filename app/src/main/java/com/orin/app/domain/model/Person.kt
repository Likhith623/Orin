package com.orin.app.domain.model

data class Person(
    val id: Long,
    val displayName: String,
    val relation: String? = null,
    val isSelf: Boolean = false,
    val isBlocked: Boolean = false,
    val avatarUri: String? = null,
    val sourceApp: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
