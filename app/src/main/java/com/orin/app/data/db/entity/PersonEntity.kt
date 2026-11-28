package com.orin.app.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Represents a known person in the Orin memory graph.
 * The self-node (device owner) is identified by [isSelf] = true and must be
 * created at onboarding — it is never auto-created from notifications.
 *
 * Schema: SRS §6.1
 */
@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** Display name — from notification sender or onboarding input. */
    val displayName: String,

    /** Semantic relation: "mother" | "coworker" | "friend" | "self" | null */
    val relation: String? = null,

    /**
     * True only for the device owner's own node.
     * Created once at onboarding, never from notifications.
     */
    val isSelf: Boolean = false,

    /** Android ContactsContract URI if the person is linked to a contact. */
    val contactRef: String? = null,

    /**
     * When true: future notifications from this person are dropped and all
     * existing attributes are purged. Enforced in two layers:
     * 1. OrinNotificationListener.onNotificationPosted()
     * 2. MemoryRepository data-access layer
     */
    val isBlocked: Boolean = false,

    /** Epoch ms when the user blocked this person. */
    val blockedAt: Long? = null,

    /** Where this person node originated: "whatsapp" | "manual" | "onboarding" */
    val sourceApp: String? = null,

    /** Local URI to avatar image (from linked Android contact). */
    val avatarUri: String? = null,

    val createdAt: Long,
    val updatedAt: Long,
)
