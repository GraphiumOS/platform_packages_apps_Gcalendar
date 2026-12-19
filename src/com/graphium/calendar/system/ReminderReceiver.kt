package com.graphium.calendar.system

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.graphium.calendar.CalendarApp
import com.graphium.calendar.MainActivity
import com.graphium.calendar.R
import com.graphium.calendar.data.CalendarRepository

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
        val notificationId = (eventId.takeIf { it > 0 } ?: intent.getLongExtra(EXTRA_TASK_ID, 100L)).toInt()

        when (intent.action) {
            ACTION_SNOOZE -> {
                NotificationManagerCompat.from(context).cancel(notificationId)
                ReminderScheduler.scheduleSnooze(
                    context = context,
                    eventId = eventId,
                    title = intent.getStringExtra(EXTRA_TITLE) ?: "Upcoming Event",
                    location = intent.getStringExtra(EXTRA_LOCATION) ?: "",
                    meetingLink = intent.getStringExtra(EXTRA_MEETING_LINK) ?: "",
                    isPrivate = intent.getBooleanExtra(EXTRA_IS_PRIVATE, false),
                    persistent = intent.getBooleanExtra(EXTRA_PERSISTENT, false),
                    snoozeMinutes = 10
                )
            }

            ACTION_MARK_DONE -> {
                NotificationManagerCompat.from(context).cancel(notificationId)
                if (eventId > 0L) {
                    CalendarRepository.getInstance(context).markEventCompleted(eventId, true)
                    LiveEventNotificationManager.updateLiveNotification(context)
                }
            }

            ACTION_DISMISS_LIVE_EVENT -> {
                LiveEventNotificationManager.markOccurrenceDismissed(
                    context,
                    intent.getStringExtra(EXTRA_OCCURRENCE_KEY)
                )
            }

            ACTION_TASK_FOLLOW_UP -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Unfinished Task"
                postSimpleNotification(
                    context = context,
                    notificationId = notificationId + 10_000,
                    title = "Follow-up: $title",
                    body = "Still unfinished — tap to review your tasks.",
                    isPrivate = false,
                    persistent = false
                )
            }

            else -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Calendar Event"
                val location = intent.getStringExtra(EXTRA_LOCATION).orEmpty()
                val meetingLink = intent.getStringExtra(EXTRA_MEETING_LINK).orEmpty()
                val isPrivate = intent.getBooleanExtra(EXTRA_IS_PRIVATE, false)
                val persistent = intent.getBooleanExtra(EXTRA_PERSISTENT, false)
                val minutesBefore = intent.getIntExtra(EXTRA_MINUTES_BEFORE, 0)

                val subtitle = buildString {
                    append(if (minutesBefore > 0) "Starts in $minutesBefore min" else "Starting now")
                    if (!isPrivate && location.isNotBlank()) append(" • $location")
                }

                postEventNotification(
                    context = context,
                    notificationId = notificationId,
                    eventId = eventId,
                    title = title,
                    body = subtitle,
                    location = location,
                    meetingLink = meetingLink,
                    isPrivate = isPrivate,
                    persistent = persistent
                )
            }
        }
    }

    @Suppress("LongParameterList")
    private fun postEventNotification(
        context: Context,
        notificationId: Int,
        eventId: Long,
        title: String,
        body: String,
        location: String,
        meetingLink: String,
        isPrivate: Boolean,
        persistent: Boolean
    ) {
        if (!canPostNotifications(context)) return

        val openIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 1000,
            Intent(context, ReminderReceiver::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(EXTRA_EVENT_ID, eventId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_LOCATION, location)
                putExtra(EXTRA_MEETING_LINK, meetingLink)
                putExtra(EXTRA_IS_PRIVATE, isPrivate)
                putExtra(EXTRA_PERSISTENT, persistent)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 2000,
            Intent(context, ReminderReceiver::class.java).apply {
                action = ACTION_MARK_DONE
                putExtra(EXTRA_EVENT_ID, eventId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicVersion = NotificationCompat.Builder(context, CalendarApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_calendar)
            .setContentTitle("Private calendar event")
            .setContentText("Unlock device to view event details")
            .build()

        val builder = NotificationCompat.Builder(context, CalendarApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_calendar)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(openIntent)
            .setAutoCancel(!persistent)
            .setOngoing(persistent)
            .setVisibility(if (isPrivate) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .setPublicVersion(publicVersion)
            .addAction(0, "Snooze 10m", snoozeIntent)
            .addAction(0, "Mark Done", doneIntent)

        if (meetingLink.isNotBlank() && !isPrivate) {
            val joinPending = PendingIntent.getActivity(
                context,
                notificationId + 3000,
                Intent(Intent.ACTION_VIEW, Uri.parse(meetingLink)),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Join", joinPending)
        }

        if (canPostNotifications(context)) {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    private fun postSimpleNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        isPrivate: Boolean,
        persistent: Boolean
    ) {
        if (!canPostNotifications(context)) return
        val openIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply { action = MainActivity.ACTION_OPEN_TASKS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CalendarApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_tasks)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openIntent)
            .setAutoCancel(!persistent)
            .setVisibility(if (isPrivate) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    private fun canPostNotifications(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    companion object {
        const val ACTION_EVENT_REMINDER = "com.graphium.calendar.ACTION_EVENT_REMINDER"
        const val ACTION_TASK_FOLLOW_UP = "com.graphium.calendar.ACTION_TASK_FOLLOW_UP"
        const val ACTION_SNOOZE = "com.graphium.calendar.ACTION_SNOOZE"
        const val ACTION_MARK_DONE = "com.graphium.calendar.ACTION_MARK_DONE"
        const val ACTION_DISMISS_LIVE_EVENT = "com.graphium.calendar.ACTION_DISMISS_LIVE_EVENT"

        const val EXTRA_EVENT_ID = "extra_event_id"
        const val EXTRA_OCCURRENCE_KEY = "extra_occurrence_key"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_LOCATION = "extra_location"
        const val EXTRA_MEETING_LINK = "extra_meeting_link"
        const val EXTRA_IS_PRIVATE = "extra_is_private"
        const val EXTRA_PERSISTENT = "extra_persistent"
        const val EXTRA_MINUTES_BEFORE = "extra_minutes_before"
    }
}
