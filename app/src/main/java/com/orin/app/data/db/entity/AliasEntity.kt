package com.orin.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Known aliases / alternative names for a person.
 * Checked first in entity resolution before fuzzy display_name matching.
 *
 * The alias → person mapping is intentionally one-to-one for Phase 1.
 * Ambiguous aliases (same alias → multiple people) should route to the
 * clarify tool, not silently pick one.
 *
 * Schema: SRS §6.1
 */
@Entity(
    tableName = "person_aliases",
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
        Index(value = ["alias"], unique = true),  // COLLATE NOCASE enforced in DAO query
    ]
)
data class AliasEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val personId: Long,

    /**
     * The alias text (case-insensitive uniqueness enforced by unique index + DAO).
     * Examples: "mom", "amma", "mother", "I", "me", "myself" (seeded for self-node).
     */
    val alias: String,

    val createdAt: Long,
)
