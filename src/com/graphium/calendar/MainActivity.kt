package com.graphium.calendar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.graphium.calendar.data.CalendarPreferences
import com.graphium.calendar.data.IcsManager
import com.graphium.calendar.model.AppThemeMode
import com.graphium.calendar.model.CalendarViewMode
import com.graphium.calendar.ui.CalendarViewModel
import com.graphium.calendar.ui.compose.CalendarMainApp
import com.graphium.calendar.ui.compose.components.CalendarRootTab
import com.graphium.calendar.ui.compose.theme.GraphiumCalendarTheme
import com.graphium.calendar.ui.editor.EventEditorActivity
import com.graphium.calendar.ui.settings.SettingsActivity
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

class MainActivity : AppCompatActivity() {

    private val viewModel: CalendarViewModel by viewModels()

    private var activeRootTab by mutableStateOf(CalendarRootTab.CALENDAR)
    private var detailEventId by mutableStateOf<Long?>(null)
    private var themeMode by mutableStateOf(AppThemeMode.SYSTEM)
    private var dynamicColor by mutableStateOf(true)
    private var hidePrivateDetails by mutableStateOf(false)
    private var firstDayOfWeek by mutableStateOf(DayOfWeek.MONDAY)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.syncSystemSurfaces()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        syncPreferences()
        requestNotificationPermissionIfNeeded()

        setContent {
            GraphiumCalendarTheme(
                themeMode = themeMode,
                dynamicColor = dynamicColor,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    CalendarMainApp(
                        viewModel = viewModel,
                        activeRootTab = activeRootTab,
                        onSelectRootTab = { activeRootTab = it },
                        hidePrivateDetails = hidePrivateDetails,
                        firstDayOfWeek = firstDayOfWeek,
                        detailEventId = detailEventId,
                        onOpenDetailEvent = { detailEventId = it },
                        onDismissDetailEvent = { detailEventId = null },
                        onCreateEvent = { date, hour ->
                            startActivity(EventEditorActivity.createNewIntent(this, date, hour))
                        },
                        onEditEvent = { eventId ->
                            startActivity(EventEditorActivity.createEditIntent(this, eventId))
                        },
                        onDeleteEvent = { eventId ->
                            viewModel.repository.deleteEvent(eventId)
                            viewModel.syncSystemSurfaces()
                        },
                        onOpenSettings = {
                            startActivity(Intent(this, SettingsActivity::class.java))
                        },
                        onJoinMeeting = { url ->
                            runCatching {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }.onFailure {
                                Toast.makeText(this, "Unable to open meeting link", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }
        }

        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        syncPreferences()
        viewModel.repository.refreshAll()
        viewModel.syncSystemSurfaces()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun syncPreferences() {
        val prefs = CalendarPreferences(this)
        themeMode = prefs.themeMode
        dynamicColor = prefs.dynamicColorEnabled
        hidePrivateDetails = prefs.hidePrivateDetails
        firstDayOfWeek = prefs.firstDayOfWeek
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            ACTION_QUICK_ADD -> {
                startActivity(EventEditorActivity.createNewIntent(this, viewModel.selectedDate.value))
            }
            ACTION_OPEN_AGENDA -> {
                viewModel.jumpToToday()
                viewModel.setViewMode(CalendarViewMode.AGENDA)
                activeRootTab = CalendarRootTab.CALENDAR
            }
            ACTION_OPEN_TASKS -> {
                activeRootTab = CalendarRootTab.TASKS
            }
            Intent.ACTION_VIEW -> handleAospViewIntent(intent)
        }
    }

    private fun handleAospViewIntent(intent: Intent) {
        val data = intent.data
        val mime = intent.type.orEmpty()

        // 1. .ics file import
        if (data != null && (mime.equals("text/calendar", ignoreCase = true) ||
                mime.equals("application/ics", ignoreCase = true) ||
                data.toString().endsWith(".ics", ignoreCase = true))
        ) {
            runCatching {
                val raw = contentResolver.openInputStream(data)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val targetCalId = viewModel.calendars.value.firstOrNull()?.id ?: 1L
                val parsed = IcsManager.importFromIcs(raw, targetCalId)
                if (parsed.isNotEmpty()) {
                    val count = viewModel.repository.importEvents(parsed)
                    viewModel.syncSystemSurfaces()
                    val firstDate = parsed.first().startZoned().toLocalDate()
                    viewModel.selectDate(firstDate)
                    activeRootTab = CalendarRootTab.CALENDAR
                    Toast.makeText(this, "Imported $count event(s) from calendar invite", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(this, "Unable to read calendar file", Toast.LENGTH_SHORT).show()
            }
            return
        }

        // 2. View specific event URI: content://com.android.calendar/events/<id>
        if (mime == "vnd.android.cursor.item/event" ||
            (data?.host == "com.android.calendar" && data.pathSegments.firstOrNull() == "events")
        ) {
            val eventId = data?.lastPathSegment?.toLongOrNull()
            val matched = eventId?.let { id ->
                viewModel.repository.getEventById(id)
                    ?: viewModel.events.value.firstOrNull { it.uid == "sys-cal-$id" }
            }
            if (matched != null) {
                viewModel.selectDate(matched.startZoned().toLocalDate())
                activeRootTab = CalendarRootTab.CALENDAR
                detailEventId = matched.id
                return
            }
        }

        // 3. View specific timestamp URI: content://com.android.calendar/time/<millis> or EXTRA_EVENT_BEGIN_TIME
        val epochMillis = data?.takeIf {
            it.host == "com.android.calendar" && it.pathSegments.firstOrNull() == "time"
        }?.lastPathSegment?.toLongOrNull()
            ?: intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1L).takeIf { it > 0L }

        if (epochMillis != null && epochMillis > 0L) {
            val targetDate = Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
            viewModel.selectDate(targetDate)
            activeRootTab = CalendarRootTab.CALENDAR
        }
    }

    companion object {
        const val ACTION_QUICK_ADD = "com.graphium.calendar.ACTION_QUICK_ADD"
        const val ACTION_OPEN_AGENDA = "com.graphium.calendar.ACTION_OPEN_AGENDA"
        const val ACTION_OPEN_TASKS = "com.graphium.calendar.ACTION_OPEN_TASKS"
    }
}
