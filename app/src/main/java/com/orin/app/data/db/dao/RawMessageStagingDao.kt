package com.orin.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.orin.app.data.db.entity.RawMessageStagingEntity

/**
 * DAO for the raw_message_staging table — SRS §5.4.4.
 */
@Dao
interface RawMessageStagingDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: RawMessageStagingEntity): Long

    /** Rows that haven't been triaged yet by EmbeddingGemma. */
    @Query("SELECT * FROM raw_message_staging WHERE processed = 0 AND worthy IS NULL")
    suspend fun getPendingTriage(): List<RawMessageStagingEntity>

    /** Rows triaged as worthy and not yet extracted. */
    @Query("SELECT * FROM raw_message_staging WHERE processed = 0 AND worthy = 1")
    suspend fun getWorthyPendingExtraction(): List<RawMessageStagingEntity>

    /** Rows triaged as gray area and not yet extracted. */
    @Query("SELECT * FROM raw_message_staging WHERE processed = 0 AND worthy = 2")
    suspend fun getGrayAreaPendingExtraction(): List<RawMessageStagingEntity>

    /** Total rows pending extraction — used for the backlog safety valve. */
    @Query("SELECT COUNT(*) FROM raw_message_staging WHERE processed = 0 AND worthy = 1")
    suspend fun getExtractionBacklogSize(): Int

    /** Total gray area rows pending extraction. */
    @Query("SELECT COUNT(*) FROM raw_message_staging WHERE processed = 0 AND worthy = 2")
    suspend fun getGrayAreaBacklogSize(): Int

    /** Total unprocessed rows — used for the backlog safety valve threshold. */
    @Query("SELECT COUNT(*) FROM raw_message_staging WHERE processed = 0")
    suspend fun getTotalPendingCount(): Int

    @Query("DELETE FROM raw_message_staging WHERE id = :id")
    suspend fun markDiscarded(id: Long)

    @Query("UPDATE raw_message_staging SET worthy = 1 WHERE id = :id")
    suspend fun markWorthy(id: Long)

    @Query("UPDATE raw_message_staging SET worthy = 2 WHERE id = :id")
    suspend fun markGrayArea(id: Long)

    @Query("DELETE FROM raw_message_staging WHERE id = :id")
    suspend fun markProcessed(id: Long)

    /** Check for duplicate message within a 5-second window — SRS dedup requirement. */
    @Query("""
        SELECT COUNT(*) FROM raw_message_staging
        WHERE sender_name = :senderName
          AND message_text = :messageText
          AND timestamp >= :windowStart
    """)
    suspend fun countDuplicatesInWindow(
        senderName: String,
        messageText: String,
        windowStart: Long,
    ): Int
}
