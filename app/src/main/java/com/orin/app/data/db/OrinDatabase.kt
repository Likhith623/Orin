package com.orin.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.orin.app.data.db.dao.AttributesDao
import com.orin.app.data.db.dao.ChatDao
import com.orin.app.data.db.dao.PeopleDao
import com.orin.app.data.db.dao.RawMessageStagingDao
import com.orin.app.data.db.entity.AliasEntity
import com.orin.app.data.db.entity.AttributeEntity
import com.orin.app.data.db.entity.ChatSessionEntity
import com.orin.app.data.db.entity.MessageEntity
import com.orin.app.data.db.entity.PersonEntity
import com.orin.app.data.db.entity.PersonLinkEntity
import com.orin.app.data.db.entity.RawMessageStagingEntity

/**
 * Orin's single Room database instance.
 *
 * Contains three logical schemas (SRS §6):
 *  1. Memory Graph — people, person_aliases, attributes, person_links
 *  2. Chat History — chat_sessions, messages
 *  3. Ingestion Staging — raw_message_staging (v2)
 *
 * Provided as a singleton by [com.orin.app.di.DatabaseModule].
 */
@Database(
    entities = [
        PersonEntity::class,
        AliasEntity::class,
        AttributeEntity::class,
        PersonLinkEntity::class,
        ChatSessionEntity::class,
        MessageEntity::class,
        RawMessageStagingEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class OrinDatabase : RoomDatabase() {

    abstract fun peopleDao(): PeopleDao
    abstract fun attributesDao(): AttributesDao
    abstract fun chatDao(): ChatDao
    abstract fun rawMessageStagingDao(): RawMessageStagingDao

    companion object {
        /** Migration from v1 → v2: adds raw_message_staging table. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `raw_message_staging` (
                        `id`           INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sender_name`  TEXT NOT NULL,
                        `message_text` TEXT NOT NULL,
                        `source_app`   TEXT NOT NULL,
                        `timestamp`    INTEGER NOT NULL,
                        `processed`    INTEGER NOT NULL DEFAULT 0,
                        `worthy`       INTEGER,
                        `created_at`   INTEGER NOT NULL
                    )
                """.trimIndent()
                )
            }
        }

        /** Migration from v2 → v3: adds direction to raw_message_staging. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE raw_message_staging ADD COLUMN direction TEXT NOT NULL DEFAULT 'RECEIVED'")
            }
        }

        /** Migration from v3 → v4: changes worthy from Boolean to Int for 3-state logic. SQLite type is unchanged (INTEGER). */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // No schema change required since SQLite stores Boolean as INTEGER natively.
            }
        }

        /** Migration from v4 → v5: adds unique index on sender_name + message_text to prevent duplicates. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Delete any existing duplicates so the unique index creation doesn't crash
                db.execSQL(
                    """
                    DELETE FROM raw_message_staging 
                    WHERE id NOT IN (
                        SELECT MIN(id) 
                        FROM raw_message_staging 
                        GROUP BY sender_name, message_text
                    )
                    """.trimIndent()
                )
                // 2. Create the unique index
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_raw_message_staging_sender_name_message_text` ON `raw_message_staging` (`sender_name`, `message_text`)")
            }
        }
    }
}

