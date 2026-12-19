package com.graphium.calendar.system

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.graphium.calendar.CalendarApp
import com.graphium.calendar.MainActivity
import com.graphium.calendar.R
import com.graphium.calendar.data.CalendarPreferences
import com.graphium.calendar.data.CalendarRepository
import java.time.format.DateTimeFormatter

/**
 * Provides a Live Activity / ongoing status-bar & lock-screen notification card
 * for the next upcoming or currently active calendar event.
 */
object LiveEventNotificationManager {

    private const val LIVE_NOTIFICATION_ID = 9001
    private const val PREFS_LIVE_DISMISS = "graphium_calendar_live_dismiss"
    private const val KEY_DISMISSED_OCCURRENCE = "dismissed_occurrence_key"
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    fun markOccurrenceDismissed(context: Context, occurrenceKey: String?) {
        if (occurrenceKey.isNullOrBlank()) return
        context.getSharedPreferences(PREFS_LIVE_DISMISS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DISMISSED_OCCURRENCE, occurrenceKey)
            .apply()
        NotificationManagerCompat.from(context).cancel(LIVE_NOTIFICATION_ID)
    }

    private fun getDismissedOccurrence(context: Context): String? =
        context.getSharedPreferences(PREFS_LIVE_DISMISS, Context.MODE_PRIVATE)
            .getString(KEY_DISMISSED_OCCURRENCE, null)

    fun updateLiveNotification(context: Context) {
        val nm = NotificationManagerCompat.from(context)
        val prefs = CalendarPreferences(context)
        if (!prefs.liveOngoingNotificationEnabled) {
            nm.cancel(LIVE_NOTIFICATION_ID)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val next = CalendarRepository.getInstance(context).getNextUpcomingOccurrence()
        if (next == null) {
            nm.cancel(LIVE_NOTIFICATION_ID)
            return
        }

        val occurrenceKey = "${next.event.id}_${next.occurrenceStartMillis}"
        if (getDismissedOccurrence(context) == occurrenceKey) {
            nm.cancel(LIVE_NOTIFICATION_ID)
            return
        }

        val hideDetails = next.event.isPrivate && prefs.hidePrivateDetails
        val displayTitle = if (hideDetails) "Private Event" else next.event.title
        val timeRange = if (next.event.isAllDay) {
            "All day • ${next.occurrenceDate}"
        } else {
            "${next.startZoned().format(timeFormatter)} – ${next.endZoned().format(timeFormatter)}"
        }
        val locationText = if (!hideDetails && next.event.location.isNotBlank()) " • ${next.event.location}" else ""

        val openPending = PendingIntent.getActivity(
            context,
            LIVE_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPending = PendingIntent.getBroadcast(
            context,
            LIVE_NOTIFICATION_ID + 2,
            Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderReceiver.ACTION_DISMISS_LIVE_EVENT
                putExtra(ReminderReceiver.EXTRA_OCCURRENCE_KEY, occurrenceKey)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CalendarApp.CHANNEL_LIVE_EVENT)
            .setSmallIcon(R.drawable.ic_calendar)
            .setContentTitle("Up next: $displayTitle")
            .setContentText("$timeRange$locationText")
            .setOngoing(false)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(next.occurrenceStartMillis)
            .setUsesChronometer(!next.event.isAllDay && next.occurrenceStartMillis > System.currentTimeMillis())
            .setColor(next.displayColor)
            .setVisibility(
                if (next.event.isPrivate) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setContentIntent(openPending)
            .setDeleteIntent(dismissPending)

        if (prefs.showNotificationQuickAdd) {
            val quickAddPending = PendingIntent.getActivity(
                context,
                LIVE_NOTIFICATION_ID + 1,
                Intent(context, MainActivity::class.java).apply { action = MainActivity.ACTION_QUICK_ADD },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Quick Add", quickAddPending)
        }

        nm.notify(LIVE_NOTIFICATION_ID, builder.build())
    }
}
