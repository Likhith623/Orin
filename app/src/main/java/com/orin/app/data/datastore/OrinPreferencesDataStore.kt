package com.orin.app.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

// Extension property — creates a single DataStore instance scoped to the Application
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "orin_preferences")

/**
 * Typed wrapper around Jetpack DataStore for Orin app preferences (SRS §6.3).
 *
 * Injected as a Singleton by [com.orin.app.di.DataStoreModule].
 * Use [observe] flows in ViewModels; use [get*Sync] sparingly only where a
 * suspend context is unavailable (e.g. NotificationListenerService).
 */
@Singleton
class OrinPreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val store = context.dataStore

    // ── Key definitions ───────────────────────────────────────────────────

    companion object Keys {
        val ONBOARDING_COMPLETE    = booleanPreferencesKey("onboarding_complete")
        val SELF_PERSON_ID         = longPreferencesKey("self_person_id")
        val SELECTED_MODEL         = stringPreferencesKey("selected_model")   // "E2B" | "E4B"
        val BACKEND_CACHE          = stringPreferencesKey("backend_cache")    // "NPU" | "GPU" | "CPU"
        val NOTIFICATIONS_ENABLED  = booleanPreferencesKey("notifications_enabled")
        val ALLOWED_APPS           = stringSetPreferencesKey("allowed_apps")
        val THEME_DARK_MODE        = booleanPreferencesKey("theme_dark_mode") // always true in Phase 1
        /** Epoch-ms timestamp of when the last Gray Area extraction batch was started. */
        val LAST_GRAY_AREA_SYNC_AT = longPreferencesKey("last_gray_area_sync_at")
    }

    // ── Default values ────────────────────────────────────────────────────

    private val DEFAULT_ALLOWED_APPS = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",  // WhatsApp Business
    )

    // ── Flows (observe in ViewModels) ─────────────────────────────────────

    val onboardingComplete: Flow<Boolean> = store.data.map {
        it[ONBOARDING_COMPLETE] ?: false
    }

    val selfPersonId: Flow<Long> = store.data.map {
        it[SELF_PERSON_ID] ?: -1L
    }

    val selectedModel: Flow<String> = store.data.map {
        it[SELECTED_MODEL] ?: "E2B"
    }

    val backendCache: Flow<String?> = store.data.map {
        it[BACKEND_CACHE]
    }

    val notificationsEnabled: Flow<Boolean> = store.data.map {
        it[NOTIFICATIONS_ENABLED] ?: false
    }

    val allowedApps: Flow<Set<String>> = store.data.map {
        it[ALLOWED_APPS] ?: DEFAULT_ALLOWED_APPS
    }

    val themeDarkMode: Flow<Boolean> = store.data.map {
        it[THEME_DARK_MODE] ?: true
    }

    /** Epoch-ms of last Gray Area extraction batch start. Defaults to 0 (never synced). */
    val lastGrayAreaSyncAt: Flow<Long> = store.data.map {
        it[LAST_GRAY_AREA_SYNC_AT] ?: 0L
    }

    // ── Suspend writers ───────────────────────────────────────────────────

    suspend fun setOnboardingComplete(complete: Boolean) {
        store.edit { it[ONBOARDING_COMPLETE] = complete }
    }

    suspend fun setSelfPersonId(id: Long) {
        store.edit { it[SELF_PERSON_ID] = id }
    }

    suspend fun setSelectedModel(model: String) {
        store.edit { it[SELECTED_MODEL] = model }
    }

    suspend fun setBackendCache(backend: String) {
        store.edit { it[BACKEND_CACHE] = backend }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        store.edit { it[NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setAllowedApps(apps: Set<String>) {
        store.edit { it[ALLOWED_APPS] = apps }
    }

    suspend fun setLastGrayAreaSyncAt(timestamp: Long) {
        store.edit { it[LAST_GRAY_AREA_SYNC_AT] = timestamp }
    }

    // ── Sync accessors (use sparingly — only where coroutines unavailable) ─

    /**
     * Blocking read of allowed apps. Only call from NotificationListenerService
     * where there is no coroutine scope available.
     */
    suspend fun getAllowedAppsSync(): Set<String> =
        store.data.map { it[ALLOWED_APPS] ?: DEFAULT_ALLOWED_APPS }.first()
}
