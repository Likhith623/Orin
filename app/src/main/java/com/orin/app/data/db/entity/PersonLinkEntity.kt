package com.orin.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Directed relationship link between two known people.
 * Example: personA = mom's id, personB = dad's id, relation = "married_to"
 *
 * Schema: SRS §6.1
 */
@Entity(
    tableName = "person_links",
    foreignKeys = [
        ForeignKey(
            entity        = PersonEntity::class,
            parentColumns = ["id"],
            childColumns  = ["personA"],
            onDelete      = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity        = PersonEntity::class,
            parentColumns = ["id"],
            childColumns  = ["personB"],
            onDelete      = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        androidx.room.Index(value = ["personA"]),
        androidx.room.Index(value = ["personB"])
    ]
)
data class PersonLinkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val personA: Long,
    val personB: Long,

    /**
     * Semantic relation type.
     * Examples: "mother_of" | "works_with" | "married_to" | "friend_of"
     */
    val relation: String,
)
