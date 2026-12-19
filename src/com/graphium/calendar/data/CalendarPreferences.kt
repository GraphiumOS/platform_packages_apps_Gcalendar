package com.graphium.calendar.data

import android.content.Context
import androidx.core.content.edit
import com.graphium.calendar.model.AppThemeMode
import com.graphium.calendar.model.CalendarViewMode
import java.time.DayOfWeek

class CalendarPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("graphium_calendar_prefs", Context.MODE_PRIVATE)

    var themeMode: AppThemeMode
        get() = runCatching {
            AppThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)!!)
        }.getOrDefault(AppThemeMode.SYSTEM)
        set(value) = prefs.edit { putString(KEY_THEME_MODE, value.name) }

    var dynamicColorEnabled: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)
        set(value) = prefs.edit { putBoolean(KEY_DYNAMIC_COLOR, value) }

    var lastViewMode: CalendarViewMode
        get() = runCatching {
            CalendarViewMode.valueOf(prefs.getString(KEY_VIEW_MODE, CalendarViewMode.MONTH.name)!!)
        }.getOrDefault(CalendarViewMode.MONTH)
        set(value) = prefs.edit { putString(KEY_VIEW_MODE, value.name) }

    var hidePrivateDetails: Boolean
        get() = prefs.getBoolean(KEY_HIDE_PRIVATE, false)
        set(value) = prefs.edit { putBoolean(KEY_HIDE_PRIVATE, value) }

    var liveOngoingNotificationEnabled: Boolean
        get() = prefs.getBoolean(KEY_LIVE_NOTIFICATION, false)
        set(value) = prefs.edit { putBoolean(KEY_LIVE_NOTIFICATION, value) }

    var showNotificationQuickAdd: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATION_QUICK_ADD, false)
        set(value) = prefs.edit { putBoolean(KEY_NOTIFICATION_QUICK_ADD, value) }

    var workStartHour: Int
        get() = prefs.getInt(KEY_WORK_START_HOUR, 9)
        set(value) = prefs.edit { putInt(KEY_WORK_START_HOUR, value.coerceIn(5, 14)) }

    var workEndHour: Int
        get() = prefs.getInt(KEY_WORK_END_HOUR, 18)
        set(value) = prefs.edit { putInt(KEY_WORK_END_HOUR, value.coerceIn(13, 23)) }

    var firstDayOfWeek: DayOfWeek
        get() = runCatching {
            DayOfWeek.valueOf(prefs.getString(KEY_FIRST_DOW, DayOfWeek.MONDAY.name)!!)
        }.getOrDefault(DayOfWeek.MONDAY)
        set(value) = prefs.edit { putString(KEY_FIRST_DOW, value.name) }

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_VIEW_MODE = "view_mode"
        private const val KEY_HIDE_PRIVATE = "hide_private"
        private const val KEY_LIVE_NOTIFICATION = "live_notification"
        private const val KEY_NOTIFICATION_QUICK_ADD = "notification_quick_add"
        private const val KEY_WORK_START_HOUR = "work_start_hour"
        private const val KEY_WORK_END_HOUR = "work_end_hour"
        private const val KEY_FIRST_DOW = "first_dow"
    }
}
