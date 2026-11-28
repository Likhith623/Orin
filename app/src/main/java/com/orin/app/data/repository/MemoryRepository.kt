package com.orin.app.data.repository

import com.orin.app.data.db.dao.AttributesDao
import com.orin.app.data.db.dao.PeopleDao
import com.orin.app.data.db.entity.AliasEntity
import com.orin.app.data.db.entity.AttributeEntity
import com.orin.app.data.db.entity.PersonEntity
import com.orin.app.domain.model.Attribute
import com.orin.app.domain.model.Person
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for the Orin Memory Graph (people + attributes).
 *
 * This is the single access point for all memory read/write operations —
 * ViewModels, the LiteRT-LM ToolSet, and the ExtractionWorker all go
 * through here. It maps between Room entities and clean domain models.
 *
 * SRS references: §5.3 (memory retrieval), §5.4 (extraction pipeline),
 *                  §6.1 (schema), §7.3 (privacy — block gate).
 */
@Singleton
class MemoryRepository @Inject constructor(
    private val peopleDao: PeopleDao,
    private val attributesDao: AttributesDao,
) {

    // ── People — Observation (for UI) ─────────────────────────────────────

    /** All active (non-blocked) people as a Flow — used by MemoryScreen. */
    fun observePeople(): Flow<List<Person>> =
        peopleDao.observeActive().map { list -> list.map { it.toDomain() } }

    /** All people including blocked — used by the Privacy Control settings. */
    fun observeAllPeople(): Flow<List<Person>> =
        peopleDao.observeAll().map { list -> list.map { it.toDomain() } }

    // ── People — One-Shot Reads (for tool calls) ──────────────────────────

    /** Resolve a name to a person using alias → display_name lookup chain. */
    suspend fun resolvePerson(name: String): Person? {
        // "me"/"myself"/"i" always maps to the self node — no alias needed
        if (name.lowercase() in listOf("me", "myself", "i")) {
            // Primary: isSelf=1 node
            val self = getSelf()
            if (self != null) return self
            // Fallback: recover facts stored against a "Me" person with isSelf=0
            // (happens if rememberFact ran before a self node was properly created)
            return peopleDao.searchByName("Me").firstOrNull()?.toDomain()
        }
        // Step 1: exact alias match (case-insensitive)
        val alias = peopleDao.getAliasByText(name)
        if (alias != null) {
            return peopleDao.getById(alias.personId)?.toDomain()
        }
        // Step 2: fuzzy display_name match (returns top result)
        return peopleDao.searchByName(name).firstOrNull()?.toDomain()
    }

    /** Get the device owner's self-node. Created at onboarding. */
    suspend fun getSelf(): Person? = peopleDao.getSelfNode()?.toDomain()

    /**
     * Get the canonical self node, or create it if none exists.
     * Unlike [insertPerson], this NEVER creates a duplicate — it returns
     * the existing self node's ID if one already exists.
     */
    suspend fun getOrCreateSelf(): Long {
        // Check for an existing isSelf=1 node
        val existing = peopleDao.getSelfNode()
        if (existing != null) return existing.id
        // No self node yet — check for a "Me" node created by the old broken fallback
        val meFallback = peopleDao.getAllSelfLikeNodes().firstOrNull()
        if (meFallback != null) {
            // Promote it to the canonical self node
            peopleDao.markAsSelf(meFallback.id)
            return meFallback.id
        }
        // Nothing found — create fresh
        val now = System.currentTimeMillis()
        return peopleDao.insertPerson(
            PersonEntity(
                displayName = "Me",
                isSelf      = true,
                createdAt   = now,
                updatedAt   = now,
            )
        )
    }

    /**
     * Merge all duplicate self / "Me" nodes into one canonical node.
     *
     * Picks the lowest ID node as canonical (oldest), reassigns every
     * attribute from the duplicates to it, then deletes the duplicates.
     * Safe to call repeatedly — no-ops if already clean.
     */
    suspend fun consolidateSelfNodes() {
        val allSelfLike = peopleDao.getAllSelfLikeNodes()
        if (allSelfLike.size <= 1) {
            // Nothing to consolidate; ensure the single node is marked isSelf=1
            allSelfLike.firstOrNull()?.let { peopleDao.markAsSelf(it.id) }
            return
        }
        val canonical = allSelfLike.first()   // lowest ID = oldest
        peopleDao.markAsSelf(canonical.id)
        // Reassign all attributes from duplicates to the canonical node
        for (duplicate in allSelfLike.drop(1)) {
            attributesDao.reassignPersonId(
                sourceId = duplicate.id,
                targetId = canonical.id,
            )
            peopleDao.deletePerson(duplicate.id)
        }
    }


    suspend fun getPersonById(id: Long): Person? = peopleDao.getById(id)?.toDomain()

    // ── People — Writes ───────────────────────────────────────────────────

    /**
     * Insert a new person node and their seed aliases.
     * Returns the new person's database ID.
     */
    suspend fun insertPerson(
        displayName: String,
        relation: String? = null,
        isSelf: Boolean = false,
        sourceApp: String? = null,
        aliases: List<String> = emptyList(),
    ): Long {
        val now = System.currentTimeMillis()
        val entity = PersonEntity(
            displayName = displayName,
            relation    = relation,
            isSelf      = isSelf,
            sourceApp   = sourceApp,
            createdAt   = now,
            updatedAt   = now,
        )
        val personId = peopleDao.insertPerson(entity)

        // Insert all seed aliases (ignore duplicates quietly)
        aliases.forEach { alias ->
            runCatching {
                peopleDao.insertAlias(
                    AliasEntity(
                        personId  = personId,
                        alias     = alias,
                        createdAt = now,
                    )
                )
            }
        }
        return personId
    }

    suspend fun addAlias(personId: Long, alias: String) {
        peopleDao.insertAlias(
            AliasEntity(
                personId  = personId,
                alias     = alias.trim(),
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    /**
     * Block a person — purges all their attributes and prevents future
     * notifications from being processed (SRS §7.3).
     */
    suspend fun blockPerson(personId: Long) {
        val now = System.currentTimeMillis()
        peopleDao.blockPerson(personId, now)
        attributesDao.deleteAllForPerson(personId)
    }

    suspend fun unblockPerson(personId: Long) {
        peopleDao.unblockPerson(personId)
    }

    suspend fun deletePerson(personId: Long) {
        peopleDao.deletePerson(personId)
    }

    // ── Attributes — Observation ──────────────────────────────────────────

    fun observeAttributesForPerson(personId: Long): Flow<List<Attribute>> =
        attributesDao.observeForPerson(personId).map { list -> list.map { it.toDomain() } }

    fun observeRecentAttributes(limit: Int = 3): Flow<List<Attribute>> =
        attributesDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    // ── Attributes — One-Shot Reads ───────────────────────────────────────

    suspend fun getAttributesByCategory(personId: Long, category: String): List<Attribute> =
        if (category.isEmpty()) {
            attributesDao.getAllForPerson(personId).map { it.toDomain() }
        } else {
            attributesDao.getByCategory(personId, category).map { it.toDomain() }
        }

    /** All attributes with embeddings for a person — used in cosine-similarity ranking. */
    suspend fun getAttributesWithEmbeddings(personId: Long): List<AttributeEntity> =
        attributesDao.getWithEmbeddingsForPerson(personId)

    /**
     * Get stale unconfirmed attributes (>180 days) — surfaced in the
     * Memory Screen for user review (SRS §8.3).
     */
    suspend fun getStaleAttributes(): List<Attribute> {
        val cutoff = System.currentTimeMillis() - (180L * 24 * 60 * 60 * 1000)
        return attributesDao.getStaleAttributes(cutoff).map { it.toDomain() }
    }

    /**
     * Keyword-based fallback search across every attribute in the DB.
     * Splits the query into words and looks for attributes whose text contains
     * any of those words.  Used by [AssistantToolSet.searchMemory] when the
     * named person cannot be resolved (e.g. "mother" has no person node yet).
     *
     * Returns a deduplicated list ordered by recency, at most 8 results.
     */
    suspend fun searchAcrossAllPeople(
        query: String,
        personHint: String? = null,
    ): List<Pair<Person?, Attribute>> {
        // Use meaningful words from the query plus the person hint as keywords
        val stopWords = setOf("the", "a", "an", "is", "my", "me", "of", "to", "what", "who")
        val keywords = (query.lowercase().split(Regex("\\W+")) +
            (personHint?.lowercase()?.split(Regex("\\W+")) ?: emptyList()))
            .filter { it.length > 2 && it !in stopWords }
            .distinct()

        if (keywords.isEmpty()) return emptyList()

        val seen = mutableSetOf<Long>()
        val results = mutableListOf<Pair<Person?, Attribute>>()
        for (kw in keywords) {
            for (entity in attributesDao.searchAllByKeyword(kw)) {
                if (seen.add(entity.id)) {
                    val person = peopleDao.getById(entity.personId)?.toDomain()
                    results += Pair(person, entity.toDomain())
                }
            }
        }
        return results.take(8)
    }

    // ── Attributes — Writes ───────────────────────────────────────────────

    /** Save an extracted or manually entered attribute. Returns the new ID. */
    suspend fun saveAttribute(
        personId: Long,
        category: String,
        text: String,
        sourceMessage: String? = null,
        sourceApp: String? = null,
        direction: String = "RECEIVED",
        confidence: Float = 1.0f,
    ): Long {
        val entity = AttributeEntity(
            personId      = personId,
            category      = category,
            text          = text,
            sourceMessage = sourceMessage,
            sourceApp     = sourceApp,
            direction     = direction,
            confidence    = confidence,
            createdAt     = System.currentTimeMillis(),
        )
        return attributesDao.insert(entity)
    }

    /** Write the embedding vector produced by EmbeddingGemma (async background task). */
    suspend fun saveEmbedding(attributeId: Long, embedding: ByteArray) {
        attributesDao.updateEmbedding(attributeId, embedding)
    }

    suspend fun confirmAttribute(attributeId: Long) {
        attributesDao.confirm(attributeId, System.currentTimeMillis())
    }

    suspend fun deleteAttribute(attributeId: Long) {
        attributesDao.deleteById(attributeId)
    }

    /** Wipe every attribute from the database (user-initiated via Settings). */
    suspend fun deleteAllAttributes() {
        attributesDao.deleteAll()
    }

    // ── Person mutation ───────────────────────────────────────────────────

    /** Rename the displayName of a person node. */
    suspend fun updateDisplayName(personId: Long, newName: String) {
        val entity = peopleDao.getById(personId) ?: return
        peopleDao.updatePerson(entity.copy(displayName = newName, updatedAt = System.currentTimeMillis()))
    }

    /** Remove an alias by its primary key ID. */
    suspend fun removeAlias(aliasId: Long) {
        peopleDao.deleteAlias(aliasId)
    }

    /** Observe all aliases for a person as a Flow. */
    fun observeAliasesForPerson(personId: Long): Flow<List<AliasEntity>> =
        peopleDao.observeAliasesForPerson(personId)



    private fun PersonEntity.toDomain() = Person(
        id          = id,
        displayName = displayName,
        relation    = relation,
        isSelf      = isSelf,
        isBlocked   = isBlocked,
        avatarUri   = avatarUri,
        sourceApp   = sourceApp,
        createdAt   = createdAt,
        updatedAt   = updatedAt,
    )

    private fun AttributeEntity.toDomain() = Attribute(
        id            = id,
        personId      = personId,
        category      = category,
        text          = text,
        sourceMessage = sourceMessage,
        sourceApp     = sourceApp,
        direction     = direction,
        confidence    = confidence,
        createdAt     = createdAt,
        lastConfirmed = lastConfirmed,
    )
}
