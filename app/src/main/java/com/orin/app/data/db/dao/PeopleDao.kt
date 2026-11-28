package com.orin.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.orin.app.data.db.entity.AliasEntity
import com.orin.app.data.db.entity.PersonEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PeopleDao {

    // ── Insert / Update ───────────────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPerson(person: PersonEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlias(alias: AliasEntity): Long

    @Update
    suspend fun updatePerson(person: PersonEntity)

    // ── Lookup (entity resolution) ────────────────────────────────────────

    /** Case-insensitive alias lookup — checked first in entity resolution. */
    @Query("SELECT * FROM person_aliases WHERE LOWER(alias) = LOWER(:alias) LIMIT 1")
    suspend fun getAliasByText(alias: String): AliasEntity?

    /** Get the full person node by ID. */
    @Query("SELECT * FROM people WHERE id = :id")
    suspend fun getById(id: Long): PersonEntity?

    /** Fuzzy display_name lookup (case-insensitive LIKE). */
    @Query("SELECT * FROM people WHERE LOWER(displayName) LIKE '%' || LOWER(:name) || '%' AND isBlocked = 0 LIMIT 5")
    suspend fun searchByName(name: String): List<PersonEntity>

    /** Find the self-node (device owner). There should only ever be one. */
    @Query("SELECT * FROM people WHERE isSelf = 1 LIMIT 1")
    suspend fun getSelfNode(): PersonEntity?

    /** All nodes that are self OR named 'Me' — used to find and consolidate duplicates. */
    @Query("SELECT * FROM people WHERE isSelf = 1 OR LOWER(displayName) = 'me' ORDER BY id ASC")
    suspend fun getAllSelfLikeNodes(): List<PersonEntity>

    /** Promote a node to be the canonical self node. */
    @Query("UPDATE people SET isSelf = 1 WHERE id = :personId")
    suspend fun markAsSelf(personId: Long)

    /** All people — used for Memory Screen list. */
    @Query("SELECT * FROM people ORDER BY displayName ASC")
    fun observeAll(): Flow<List<PersonEntity>>

    /** All non-blocked people. */
    @Query("SELECT * FROM people WHERE isBlocked = 0 ORDER BY displayName ASC")
    fun observeActive(): Flow<List<PersonEntity>>

    /** All aliases for a person — shown as chips in the Memory Screen. */
    @Query("SELECT * FROM person_aliases WHERE personId = :personId ORDER BY createdAt ASC")
    fun observeAliasesForPerson(personId: Long): Flow<List<AliasEntity>>

    /** Check if any node with a matching name is blocked. */
    @Query("SELECT COUNT(*) FROM people WHERE LOWER(displayName) = LOWER(:name) AND isBlocked = 1")
    suspend fun isContactBlocked(name: String): Int

    // ── Block / Unblock ───────────────────────────────────────────────────

    @Query("UPDATE people SET isBlocked = 1, blockedAt = :blockedAt WHERE id = :personId")
    suspend fun blockPerson(personId: Long, blockedAt: Long)

    @Query("UPDATE people SET isBlocked = 0, blockedAt = NULL WHERE id = :personId")
    suspend fun unblockPerson(personId: Long)

    // ── Delete ────────────────────────────────────────────────────────────

    @Query("DELETE FROM people WHERE id = :personId")
    suspend fun deletePerson(personId: Long)

    @Query("DELETE FROM person_aliases WHERE id = :aliasId")
    suspend fun deleteAlias(aliasId: Long)
}
