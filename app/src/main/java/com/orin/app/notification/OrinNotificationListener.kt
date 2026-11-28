package com.orin.app.notification

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.orin.app.data.datastore.OrinPreferencesDataStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Notification listener — SRS §5.4.2.
 *
 * Captures WhatsApp messages and feeds them into [NotificationIngestionPipeline].
 * Blocklist check happens before any storage — a blocked person's text
 * never reaches the database.
 *
 * This service must be enabled explicitly after the user grants Notification Access
 * in the onboarding flow (see [NotificationAccessScreen]).
 */
@AndroidEntryPoint
class OrinNotificationListener : NotificationListenerService() {

    @Inject
    lateinit var ingestionPipeline: NotificationIngestionPipeline

    @Inject
    lateinit var prefs: OrinPreferencesDataStore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "OrinNotificationListener"
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName

        scope.launch {
            // Allowed apps list is sourced from DataStore — single source of truth with Settings
            val allowedApps = prefs.getAllowedAppsSync()
            if (packageName !in allowedApps) return@launch

            // Notifications enabled preference check
            val notificationsEnabled = prefs.notificationsEnabled.first()
            if (!notificationsEnabled) return@launch

            val extras = sbn.notification.extras
            val contactName = extras.getString(Notification.EXTRA_TITLE) ?: return@launch
            val message = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                ?: return@launch

            // Skip group summary notifications (they contain aggregated previews, not real messages)
            if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return@launch

            Log.d(TAG, "Notification from $packageName | Contact: $contactName")

            // Blocklist enforced here — before storage
            if (ingestionPipeline.isBlocked(contactName = contactName)) {
                Log.d(TAG, "Blocked contact: $contactName, skipping")
                return@launch
            }

            ingestionPipeline.stageRawMessage(
                contactName = contactName,
                messageText = message,
                sourceApp   = packageName,
                timestamp   = sbn.postTime,
            )
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        // Not used in Phase 1
    }
}
