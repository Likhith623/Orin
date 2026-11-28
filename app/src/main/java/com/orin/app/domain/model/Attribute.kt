package com.orin.app.domain.model

data class Attribute(
    val id: Long,
    val personId: Long,
    val category: String,     // "preference" | "fact" | "event" | "opinion"
    val text: String,
    val sourceMessage: String? = null,
    val sourceApp: String? = null,
    val direction: String = "RECEIVED",
    val confidence: Float = 1.0f,
    val createdAt: Long,
    val lastConfirmed: Long? = null,
)
