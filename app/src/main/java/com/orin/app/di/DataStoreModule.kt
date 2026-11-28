package com.orin.app.di

import com.orin.app.data.datastore.OrinPreferencesDataStore
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Hilt module for DataStore.
 *
 * [OrinPreferencesDataStore] is annotated with @Singleton and @Inject,
 * so Hilt auto-provides it — no explicit @Provides method needed.
 * This module exists as a placeholder for any future DataStore-related
 * bindings (e.g. a separate Proto DataStore for sensitive data).
 */
@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule
