package com.orin.app.data.repository

import com.orin.app.data.datastore.OrinPreferencesDataStore
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for user preferences and app settings.
 *
 * Thin wrapper over [OrinPreferencesDataStore] that:
 *  - Exposes clean Flow-based APIs to ViewModels
 *  - Keeps DataStore implementation details out of the UI layer
 *  - Is the source-of-truth for model selection, notification enable state,
 *    and onboarding completion (SRS §6.3)
 *
 * Used by:
 *  - MainActivity (start destination routing)
 *  - SettingsViewModel (Privacy Control Room screen)
 *  - InferenceEngine (model variant selection — E2B vs E4B)
 *  - OrinNotificationListener (allowed-apps gating)
 */
@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: OrinPreferencesDataStore,
) {

    // ── Flows ─────────────────────────────────────────────────────────────

    val onboardingComplete: Flow<Boolean>  = dataStore.onboardingComplete
    val selfPersonId: Flow<Long>           = dataStore.selfPersonId
    val selectedModel: Flow<String>        = dataStore.selectedModel
    val backendCache: Flow<String?>        = dataStore.backendCache
    val notificationsEnabled: Flow<Boolean> = dataStore.notificationsEnabled
    val allowedApps: Flow<Set<String>>     = dataStore.allowedApps

    // ── Writes ────────────────────────────────────────────────────────────

    suspend fun completeOnboarding(selfPersonId: Long) {
        dataStore.setSelfPersonId(selfPersonId)
        dataStore.setNotificationsEnabled(true)
        dataStore.setOnboardingComplete(true)
    }

    suspend fun setSelectedModel(model: String) = dataStore.setSelectedModel(model)

    suspend fun setBackendCache(backend: String) = dataStore.setBackendCache(backend)

    suspend fun setNotificationsEnabled(enabled: Boolean) =
        dataStore.setNotificationsEnabled(enabled)

    suspend fun setAllowedApps(apps: Set<String>) = dataStore.setAllowedApps(apps)

    // ── Sync (NotificationListenerService only) ───────────────────────────

    /** Blocking read of allowed apps — only for use inside NotificationListenerService. */
    suspend fun getAllowedAppsSync(): Set<String> = dataStore.getAllowedAppsSync()
}
