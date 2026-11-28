package com.orin.app.data.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Represents a pending action that requires user confirmation before execution.
 */
sealed class PendingIntentAction {
    abstract val title: String
    abstract val description: String
    abstract fun buildIntent(): Intent

    data class Email(
        val to: String,
        val subject: String,
        val body: String
    ) : PendingIntentAction() {
        override val title = "Draft Email"
        override val description = "Draft an email to $to with subject '$subject'"

        override fun buildIntent(): Intent {
            return Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:") // only email apps should handle this
                putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            }
        }
    }

    data class CalendarEvent(
        val eventTitle: String,
        val eventDescription: String,
        val year: Int,
        val month: Int,       // 1-based (1=January)
        val day: Int,
        val startHour: Int,   // 24-hour
        val startMinute: Int,
        val durationMinutes: Int,
    ) : PendingIntentAction() {
        override val title = "Create Calendar Event"
        override val description = "Create '$eventTitle' on $day/$month/$year at ${startHour.toString().padStart(2,'0')}:${startMinute.toString().padStart(2,'0')}"

        override fun buildIntent(): Intent {
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.YEAR, year)
                set(java.util.Calendar.MONTH, month - 1)  // Calendar is 0-based
                set(java.util.Calendar.DAY_OF_MONTH, day)
                set(java.util.Calendar.HOUR_OF_DAY, startHour)
                set(java.util.Calendar.MINUTE, startMinute)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val beginMs = cal.timeInMillis
            val endMs = beginMs + (durationMinutes * 60_000L)

            return Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, eventTitle)
                putExtra(CalendarContract.Events.DESCRIPTION, eventDescription)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMs)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
            }
        }
    }
}

@Singleton
class IntentActionManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _pendingActions = MutableSharedFlow<PendingIntentAction>(extraBufferCapacity = 1)
    val pendingActions: SharedFlow<PendingIntentAction> = _pendingActions.asSharedFlow()

    fun requestAction(action: PendingIntentAction) {
        _pendingActions.tryEmit(action)
    }

    fun executeAction(action: PendingIntentAction) {
        val intent = action.buildIntent()
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
