package com.orin.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Staging table for raw WhatsApp notifications — SRS §5.4.4.
 *
 * Messages land here immediately after capture, before any heavy LLM processing.
 * This decouples the capture path from the extraction path entirely.
 *
 * Columns:
 *  - [worthy]    NULL = not yet triaged by EmbeddingGemma
 *                true  = memory-worthy → queued for Gemma 4 extraction
 *                false = discarded after triage
 *  - [processed] false = pending, true = done (extracted or discarded)
 */
@Entity(
    tableName = "raw_message_staging",
    indices = [
        androidx.room.Index(value = ["sender_name", "message_text"], unique = true)
    ]
)
data class RawMessageStagingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "sender_name")
    val senderName: String,

    @ColumnInfo(name = "message_text")
    val messageText: String,

    @ColumnInfo(name = "source_app")
    val sourceApp: String,        // e.g. com.whatsapp

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,          // Unix ms from notification

    @ColumnInfo(name = "processed")
    val processed: Boolean = false,

    @ColumnInfo(name = "worthy")
    val worthy: Int? = null,  // null = pending, 0 = junk, 1 = worthy, 2 = gray area

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    
    @ColumnInfo(name = "direction")
    val direction: String = "RECEIVED",
)
