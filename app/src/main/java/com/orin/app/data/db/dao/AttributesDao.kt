package com.orin.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.orin.app.data.db.entity.AttributeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AttributesDao {

    // ── Insert / Update ───────────────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(attribute: AttributeEntity): Long

    @Update
    suspend fun update(attribute: AttributeEntity)

    /** Write the embedding vector for an attribute after background processing. */
    @Query("UPDATE attributes SET embedding = :embedding WHERE id = :id")
    suspend fun updateEmbedding(id: Long, embedding: ByteArray)

    /** Confirm an attribute — updates lastConfirmed timestamp. */
    @Query("UPDATE attributes SET lastConfirmed = :timestamp WHERE id = :id")
    suspend fun confirm(id: Long, timestamp: Long)

    // ── Retrieval (used by MemoryRepository) ──────────────────────────────

    /** All attributes for a person, ordered by creation date desc. */
    @Query("SELECT * FROM attributes WHERE personId = :personId ORDER BY createdAt DESC")
    fun observeForPerson(personId: Long): Flow<List<AttributeEntity>>

    /** Attributes for a person filtered by category. */
    @Query("SELECT * FROM attributes WHERE personId = :personId AND category = :category ORDER BY createdAt DESC")
    suspend fun getByCategory(personId: Long, category: String): List<AttributeEntity>

    /** All attributes for a person across all categories — used by AssistantToolSet. */
    @Query("SELECT * FROM attributes WHERE personId = :personId ORDER BY createdAt DESC")
    suspend fun getAllForPerson(personId: Long): List<AttributeEntity>

    /** All attributes with embeddings — used for cross-person semantic search. */
    @Query("SELECT * FROM attributes WHERE embedding IS NOT NULL")
    suspend fun getAllWithEmbeddings(): List<AttributeEntity>

    /** All attributes for a person with embeddings — for ranked retrieval. */
    @Query("SELECT * FROM attributes WHERE personId = :personId AND embedding IS NOT NULL ORDER BY confidence DESC")
    suspend fun getWithEmbeddingsForPerson(personId: Long): List<AttributeEntity>

    /**
     * Attributes older than [cutoffMs] with no confirmation — flagged for
     * 180-day review in Memory Screen (SRS §8.3).
     */
    @Query("SELECT * FROM attributes WHERE lastConfirmed IS NULL AND createdAt < :cutoffMs")
    suspend fun getStaleAttributes(cutoffMs: Long): List<AttributeEntity>

    // ── Memory Snapshot Widget ────────────────────────────────────────────

    /** Last N attributes across all people — for the Home dashboard snapshot widget. */
    @Query("SELECT * FROM attributes ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 3): Flow<List<AttributeEntity>>

    // ── Cross-person keyword search ───────────────────────────────────────

    /**
     * Full-text keyword search across ALL attributes.
     * Used as a fallback in [searchMemory] when the named person is not found.
     * The [keyword] should be a single lowercase word (caller splits multi-word queries).
     */
    @Query("SELECT * FROM attributes WHERE LOWER(text) LIKE '%' || LOWER(:keyword) || '%' ORDER BY createdAt DESC LIMIT 10")
    suspend fun searchAllByKeyword(keyword: String): List<AttributeEntity>

    // ── Delete ────────────────────────────────────────────────────────────

    @Query("DELETE FROM attributes WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Delete all attributes for a person (called on block). */
    @Query("DELETE FROM attributes WHERE personId = :personId")
    suspend fun deleteAllForPerson(personId: Long)

    /** Reassign all attributes from one person to another — used by self-node consolidation. */
    @Query("UPDATE attributes SET personId = :targetId WHERE personId = :sourceId")
    suspend fun reassignPersonId(sourceId: Long, targetId: Long)

    /** Bulk delete stale unconfirmed attributes (user-initiated clear). */
    @Query("DELETE FROM attributes WHERE lastConfirmed IS NULL AND createdAt < :cutoffMs")
    suspend fun deleteStaleAttributes(cutoffMs: Long)

    /** Delete every attribute — used by Settings "Delete all memory". */
    @Query("DELETE FROM attributes")
    suspend fun deleteAll()
}
