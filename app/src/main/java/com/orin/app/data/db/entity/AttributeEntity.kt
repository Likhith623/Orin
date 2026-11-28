package com.orin.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Facts, preferences, and events extracted for a specific person.
 * The [embedding] column stores the EmbeddingGemma float32 vector as a raw BLOB,
 * used for cosine-similarity ranking (SRS §5.3.1 step 4).
 *
 * Schema: SRS §6.1
 */
@Entity(
    tableName = "attributes",
    foreignKeys = [
        ForeignKey(
            entity        = PersonEntity::class,
            parentColumns = ["id"],
            childColumns  = ["personId"],
            onDelete      = ForeignKey.CASCADE,
        )
    ],
    indices = [
        Index(value = ["personId"]),
        Index(value = ["personId", "category"]),
        Index(value = ["personId", "direction"]),
    ]
)
data class AttributeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val personId: Long,

    /**
     * Semantic category of this fact.
     * Allowed values: "preference" | "fact" | "event" | "opinion"
     */
    val category: String,

    /** The extracted fact text, e.g. "likes apples", "is vegetarian". */
    val text: String,

    /** Original raw message the fact was extracted from (shown in Memory UI). */
    val sourceMessage: String? = null,

    /** Which app produced this attribute: "whatsapp" | "manual" | "onboarding". */
    val sourceApp: String? = null,

    /**
     * Message direction relative to the device owner.
     * Phase 1: always "RECEIVED" (notification-only ingestion).
     * Phase 2: "SENT" populated by WhatsApp .txt export parser.
     *
     * RECEIVED = contact said this about themselves (high-confidence self-report).
     * SENT     = user said this (could be about self or contact).
     */
    val direction: String = "RECEIVED",

    /**
     * Extraction confidence from the LLM, 0.0–1.0.
     * Manual facts via rememberFact default to 1.0.
     */
    val confidence: Float = 1.0f,

    /**
     * Raw byte array of the EmbeddingGemma float32 vector.
     * Null until EmbeddingGemma processes this attribute (async background task).
     */
    val embedding: ByteArray? = null,

    val createdAt: Long,

    /**
     * Epoch ms when the user or a new observation confirmed this fact.
     * Null means unconfirmed. SRS §8.3: attributes older than 180 days
     * with lastConfirmed = null are flagged for review.
     */
    val lastConfirmed: Long? = null,
) {
    // ByteArray requires custom equals/hashCode for correct data-class behaviour
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AttributeEntity) return false
        return id == other.id &&
            personId == other.personId &&
            category == other.category &&
            text == other.text &&
            sourceMessage == other.sourceMessage &&
            sourceApp == other.sourceApp &&
            direction == other.direction &&
            confidence == other.confidence &&
            (embedding?.contentEquals(other.embedding ?: byteArrayOf()) ?: (other.embedding == null)) &&
            createdAt == other.createdAt &&
            lastConfirmed == other.lastConfirmed
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + personId.hashCode()
        result = 31 * result + category.hashCode()
        result = 31 * result + text.hashCode()
        result = 31 * result + (sourceMessage?.hashCode() ?: 0)
        result = 31 * result + (sourceApp?.hashCode() ?: 0)
        result = 31 * result + direction.hashCode()
        result = 31 * result + confidence.hashCode()
        result = 31 * result + (embedding?.contentHashCode() ?: 0)
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + (lastConfirmed?.hashCode() ?: 0)
        return result
    }
}
