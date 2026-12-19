package com.graphium.calendar.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.graphium.calendar.data.CalendarRepository

/**
 * Standard AOSP Calendar boot & time-change receiver.
 * Restores scheduled reminders, updates widgets, and refreshes the live upcoming
 * event notification after device reboot, timezone change, or date rollover.
 */
class BootRescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return

        val repo = CalendarRepository.getInstance(context)
        val now = System.currentTimeMillis()
        repo.events.value
            .filter { !it.isCompleted && it.endEpochMillis >= now }
            .forEach { ReminderScheduler.scheduleEventReminders(context, it) }

        CalendarAppWidgetProvider.requestWidgetUpdate(context)
        LiveEventNotificationManager.updateLiveNotification(context)
    }

    companion object {
        private val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED
        )
    }
}
