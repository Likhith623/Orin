package com.orin.app.di

import android.content.Context
import androidx.room.Room
import com.orin.app.data.db.OrinDatabase
import com.orin.app.data.db.dao.AttributesDao
import com.orin.app.data.db.dao.ChatDao
import com.orin.app.data.db.dao.PeopleDao
import com.orin.app.data.db.dao.RawMessageStagingDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideOrinDatabase(@ApplicationContext context: Context): OrinDatabase =
        Room.databaseBuilder(
            context,
            OrinDatabase::class.java,
            "orin_memory.db"
        )
            .addMigrations(OrinDatabase.MIGRATION_1_2, OrinDatabase.MIGRATION_2_3, OrinDatabase.MIGRATION_3_4, OrinDatabase.MIGRATION_4_5)
            .build()

    @Provides
    @Singleton
    fun providePeopleDao(db: OrinDatabase): PeopleDao = db.peopleDao()

    @Provides
    @Singleton
    fun provideAttributesDao(db: OrinDatabase): AttributesDao = db.attributesDao()

    @Provides
    @Singleton
    fun provideChatDao(db: OrinDatabase): ChatDao = db.chatDao()

    @Provides
    @Singleton
    fun provideRawMessageStagingDao(db: OrinDatabase): RawMessageStagingDao =
        db.rawMessageStagingDao()
}
