package com.graphium.calendar.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.graphium.calendar.model.CalendarEvent
import com.graphium.calendar.model.TaskItem

object ReminderScheduler {

    fun scheduleEventReminders(context: Context, event: CalendarEvent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = System.currentTimeMillis()
        cancelEventReminders(context, event.id)

        event.remindersMinutes.forEachIndexed { idx, minutesBefore ->
            val triggerAt = event.startEpochMillis - (minutesBefore * 60_000L)
            if (triggerAt <= now) return@forEachIndexed
            val requestCode = buildRequestCode(event.id, idx)
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderReceiver.ACTION_EVENT_REMINDER
                putExtra(ReminderReceiver.EXTRA_EVENT_ID, event.id)
                putExtra(ReminderReceiver.EXTRA_TITLE, event.title)
                putExtra(ReminderReceiver.EXTRA_LOCATION, event.location)
                putExtra(ReminderReceiver.EXTRA_MEETING_LINK, event.meetingLink)
                putExtra(ReminderReceiver.EXTRA_IS_PRIVATE, event.isPrivate)
                putExtra(ReminderReceiver.EXTRA_PERSISTENT, event.persistentAlert)
                putExtra(ReminderReceiver.EXTRA_MINUTES_BEFORE, minutesBefore)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleSafe(alarmManager, triggerAt, pending)
        }
    }

    fun cancelEventReminders(context: Context, eventId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (idx in 0..5) {
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderReceiver.ACTION_EVENT_REMINDER
            }
            val pending = PendingIntent.getBroadcast(
                context,
                buildRequestCode(eventId, idx),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pending != null) {
                alarmManager.cancel(pending)
                pending.cancel()
            }
        }
    }

    fun scheduleSnooze(
        context: Context,
        eventId: Long,
        title: String,
        location: String,
        meetingLink: String,
        isPrivate: Boolean,
        persistent: Boolean,
        snoozeMinutes: Int = 10
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = System.currentTimeMillis() + snoozeMinutes * 60_000L
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_EVENT_REMINDER
            putExtra(ReminderReceiver.EXTRA_EVENT_ID, eventId)
            putExtra(ReminderReceiver.EXTRA_TITLE, title)
            putExtra(ReminderReceiver.EXTRA_LOCATION, location)
            putExtra(ReminderReceiver.EXTRA_MEETING_LINK, meetingLink)
            putExtra(ReminderReceiver.EXTRA_IS_PRIVATE, isPrivate)
            putExtra(ReminderReceiver.EXTRA_PERSISTENT, persistent)
            putExtra(ReminderReceiver.EXTRA_MINUTES_BEFORE, 0)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            buildRequestCode(eventId, 9),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleSafe(alarmManager, triggerAt, pending)
    }

    fun scheduleTaskFollowUp(context: Context, task: TaskItem) {
        val due = task.dueDateMillis ?: return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = due + task.followUpMinutes * 60_000L
        if (triggerAt <= System.currentTimeMillis()) return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_TASK_FOLLOW_UP
            putExtra(ReminderReceiver.EXTRA_TASK_ID, task.id)
            putExtra(ReminderReceiver.EXTRA_TITLE, task.title)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            (500_000 + task.id).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleSafe(alarmManager, triggerAt, pending)
    }

    private fun scheduleSafe(alarmManager: AlarmManager, triggerAtMillis: Long, pending: PendingIntent) {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }

    private fun buildRequestCode(eventId: Long, index: Int): Int = ((eventId * 10) + index).toInt()
}
