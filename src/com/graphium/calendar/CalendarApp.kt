package com.graphium.calendar

import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.graphium.calendar.data.CalendarPreferences
import com.graphium.calendar.model.AppThemeMode
import com.graphium.calendar.system.LiveEventNotificationManager

class CalendarApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val prefs = CalendarPreferences(this)
        applyNightMode(prefs.themeMode)
        createNotificationChannels()
        LiveEventNotificationManager.updateLiveNotification(this)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val reminders = NotificationChannel(
                CHANNEL_REMINDERS,
                "Event & Task Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts for upcoming events, persistent alerts, and task follow-ups"
            }
            val live = NotificationChannel(
                CHANNEL_LIVE_EVENT,
                "Live Upcoming Event",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing status bar & lock screen notification for your next event"
                setShowBadge(false)
            }
            nm.createNotificationChannels(listOf(reminders, live))
        }
    }

    companion object {
        const val CHANNEL_REMINDERS = "calendar_reminders"
        const val CHANNEL_LIVE_EVENT = "calendar_live_event"

        fun applyNightMode(mode: AppThemeMode) {
            val nightMode = when (mode) {
                AppThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                AppThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                AppThemeMode.DARK, AppThemeMode.AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
            }
            AppCompatDelegate.setDefaultNightMode(nightMode)
        }

        fun applyActivityTheme(activity: Activity) {
            val prefs = CalendarPreferences(activity)
            if (prefs.themeMode == AppThemeMode.AMOLED) {
                activity.setTheme(R.style.Theme_Calendar_Amoled)
            } else {
                activity.setTheme(R.style.Theme_Calendar)
            }
            if (prefs.dynamicColorEnabled) {
                DynamicColors.applyToActivityIfAvailable(activity)
            }
        }

        /**
         * Configures edge-to-edge system bars so the status bar, gesture bar,
         * 3-button navigation bar, and keyboard/accessibility bottom bar match
         * the active surface color with proper icon contrast.
         */
        fun configureSystemBars(activity: Activity, matchBottomNavSurface: Boolean) {
            val window = activity.window
            WindowCompat.setDecorFitsSystemWindows(window, false)

            val prefs = CalendarPreferences(activity)
            val isDark = when (prefs.themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK, AppThemeMode.AMOLED -> true
                AppThemeMode.SYSTEM -> {
                    (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES
                }
            }

            val navAttr = if (matchBottomNavSurface) {
                com.google.android.material.R.attr.colorSurfaceContainer
            } else {
                com.google.android.material.R.attr.colorSurface
            }
            val navColor = MaterialColors.getColor(
                activity,
                navAttr,
                if (isDark) Color.BLACK else Color.WHITE
            )

            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = navColor
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }

            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }
}
