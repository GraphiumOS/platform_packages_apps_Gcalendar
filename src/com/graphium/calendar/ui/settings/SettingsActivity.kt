package com.graphium.calendar.ui.settings

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graphium.calendar.CalendarApp
import com.graphium.calendar.data.CalendarPreferences
import com.graphium.calendar.data.CalendarRepository
import com.graphium.calendar.data.IcsManager
import com.graphium.calendar.model.AccessLevel
import com.graphium.calendar.model.AccountType
import com.graphium.calendar.model.AppThemeMode
import com.graphium.calendar.model.CalendarAccount
import com.graphium.calendar.system.CalendarAppWidgetProvider
import com.graphium.calendar.system.LiveEventNotificationManager
import com.graphium.calendar.ui.compose.components.GraphiumExpressiveSwitch
import com.graphium.calendar.ui.compose.components.GraphiumFilterPill
import com.graphium.calendar.ui.compose.components.GraphiumSectionHeader
import com.graphium.calendar.ui.compose.components.GraphiumSegmentedRow
import com.graphium.calendar.ui.compose.components.GraphiumSubpageTopBar
import com.graphium.calendar.ui.compose.components.GraphiumTone
import com.graphium.calendar.ui.compose.components.GraphiumTopGradientBackdrop
import com.graphium.calendar.ui.compose.theme.GraphiumCalendarTheme
import java.time.DayOfWeek

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: CalendarPreferences
    private lateinit var repo: CalendarRepository

    private var themeMode by mutableStateOf(AppThemeMode.SYSTEM)
    private var dynamicColor by mutableStateOf(true)
    private var hidePrivate by mutableStateOf(false)
    private var liveNotif by mutableStateOf(false)
    private var notifQuickAdd by mutableStateOf(false)
    private var firstDayOfWeek by mutableStateOf(DayOfWeek.MONDAY)

    private val exportIcsLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val ics = IcsManager.exportToIcs(repo.events.value)
                contentResolver.openOutputStream(uri)?.use { it.write(ics.toByteArray()) }
                Toast.makeText(this, "Exported ${repo.events.value.size} events to .ics", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importIcsLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val targetCalId = repo.calendars.value.firstOrNull()?.id ?: 1L
                val parsed = IcsManager.importFromIcs(raw, targetCalId)
                val count = repo.importEvents(parsed)
                CalendarAppWidgetProvider.requestWidgetUpdate(this)
                LiveEventNotificationManager.updateLiveNotification(this)
                Toast.makeText(this, "Imported $count event(s) from .ics", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this, "Import failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        prefs = CalendarPreferences(this)
        repo = CalendarRepository.getInstance(this)
        themeMode = prefs.themeMode
        dynamicColor = prefs.dynamicColorEnabled
        hidePrivate = prefs.hidePrivateDetails
        liveNotif = prefs.liveOngoingNotificationEnabled
        notifQuickAdd = prefs.showNotificationQuickAdd
        firstDayOfWeek = prefs.firstDayOfWeek

        setContent {
            GraphiumCalendarTheme(
                themeMode = themeMode,
                dynamicColor = dynamicColor,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    SettingsScreenContent()
                }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun SettingsScreenContent() {
        val calendars by repo.calendars.collectAsStateWithLifecycle()
        var showAddCalendarDialog by remember { mutableStateOf(false) }

        Box(modifier = Modifier.fillMaxSize()) {
            GraphiumTopGradientBackdrop(height = 200.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                GraphiumSubpageTopBar(
                    title = "Settings",
                    subtitle = "Graphium Calendar preferences",
                    onBack = { finish() },
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    // Appearance
                    item(key = "appearance") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GraphiumSectionHeader(title = "APPEARANCE")
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text("Theme Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            AppThemeMode.entries.forEach { mode ->
                                                GraphiumFilterPill(
                                                    label = mode.label,
                                                    selected = themeMode == mode,
                                                    onClick = {
                                                        themeMode = mode
                                                        prefs.themeMode = mode
                                                        CalendarApp.applyNightMode(mode)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                                GraphiumSegmentedRow(
                                    title = "Dynamic Wallpaper Color",
                                    subtitle = "Adapt colors from your wallpaper (off uses Graphium Sky)",
                                    icon = Icons.Rounded.Palette,
                                    tone = GraphiumTone.PRIMARY,
                                    index = 1,
                                    count = 2,
                                    onClick = {
                                        dynamicColor = !dynamicColor
                                        prefs.dynamicColorEnabled = dynamicColor
                                    },
                                    trailingContent = {
                                        GraphiumExpressiveSwitch(
                                            checked = dynamicColor,
                                            onCheckedChange = {
                                                dynamicColor = it
                                                prefs.dynamicColorEnabled = it
                                            },
                                        )
                                    },
                                )
                            }
                        }
                    }

                    // Calendar Preferences & Privacy
                    item(key = "privacy_notifs") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GraphiumSectionHeader(title = "PRIVACY & NOTIFICATIONS")
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text("Start Week On", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(DayOfWeek.MONDAY to "Monday", DayOfWeek.SUNDAY to "Sunday", DayOfWeek.SATURDAY to "Saturday").forEach { (dow, label) ->
                                                GraphiumFilterPill(
                                                    label = label,
                                                    selected = firstDayOfWeek == dow,
                                                    onClick = {
                                                        firstDayOfWeek = dow
                                                        prefs.firstDayOfWeek = dow
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                                GraphiumSegmentedRow(
                                    title = "Hide Private Event Details",
                                    subtitle = "Mask private titles on schedule, widget & notifications",
                                    icon = Icons.Rounded.Lock,
                                    tone = GraphiumTone.SECONDARY,
                                    index = 1,
                                    count = 4,
                                    onClick = {
                                        hidePrivate = !hidePrivate
                                        prefs.hidePrivateDetails = hidePrivate
                                        LiveEventNotificationManager.updateLiveNotification(this@SettingsActivity)
                                        CalendarAppWidgetProvider.requestWidgetUpdate(this@SettingsActivity)
                                    },
                                    trailingContent = {
                                        GraphiumExpressiveSwitch(
                                            checked = hidePrivate,
                                            onCheckedChange = {
                                                hidePrivate = it
                                                prefs.hidePrivateDetails = it
                                                LiveEventNotificationManager.updateLiveNotification(this@SettingsActivity)
                                                CalendarAppWidgetProvider.requestWidgetUpdate(this@SettingsActivity)
                                            },
                                        )
                                    },
                                )
                                GraphiumSegmentedRow(
                                    title = "Live Ongoing Event Notification",
                                    subtitle = "Show your active or upcoming event in the notification shade",
                                    icon = Icons.Rounded.NotificationsActive,
                                    tone = GraphiumTone.PRIMARY,
                                    index = 2,
                                    count = 4,
                                    onClick = {
                                        liveNotif = !liveNotif
                                        prefs.liveOngoingNotificationEnabled = liveNotif
                                        LiveEventNotificationManager.updateLiveNotification(this@SettingsActivity)
                                    },
                                    trailingContent = {
                                        GraphiumExpressiveSwitch(
                                            checked = liveNotif,
                                            onCheckedChange = {
                                                liveNotif = it
                                                prefs.liveOngoingNotificationEnabled = it
                                                LiveEventNotificationManager.updateLiveNotification(this@SettingsActivity)
                                            },
                                        )
                                    },
                                )
                                GraphiumSegmentedRow(
                                    title = "Notification Quick-Add Action",
                                    subtitle = "Include a quick + Event action on the ongoing notification",
                                    icon = Icons.Rounded.Add,
                                    tone = GraphiumTone.TERTIARY,
                                    index = 3,
                                    count = 4,
                                    onClick = {
                                        if (liveNotif) {
                                            notifQuickAdd = !notifQuickAdd
                                            prefs.showNotificationQuickAdd = notifQuickAdd
                                            LiveEventNotificationManager.updateLiveNotification(this@SettingsActivity)
                                        }
                                    },
                                    trailingContent = {
                                        GraphiumExpressiveSwitch(
                                            checked = notifQuickAdd,
                                            enabled = liveNotif,
                                            onCheckedChange = {
                                                notifQuickAdd = it
                                                prefs.showNotificationQuickAdd = it
                                                LiveEventNotificationManager.updateLiveNotification(this@SettingsActivity)
                                            },
                                        )
                                    },
                                )
                            }
                        }
                    }

                    // Calendars management
                    item(key = "calendars") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GraphiumSectionHeader(
                                title = "CALENDARS (${calendars.size})",
                                trailing = {
                                    FilledTonalButton(
                                        onClick = { showAddCalendarDialog = true },
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) {
                                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                        Text(" Add")
                                    }
                                },
                            )
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                calendars.forEachIndexed { idx, cal ->
                                    val meta = buildList {
                                        add(cal.accountType.label)
                                        if (cal.isPrivate) add("Private")
                                    }.joinToString(" • ")
                                    GraphiumSegmentedRow(
                                        title = cal.name,
                                        subtitle = meta,
                                        leadingContent = {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(cal.colorInt)),
                                            )
                                        },
                                        trailingContent = if (calendars.size > 1) {
                                            {
                                                IconButton(onClick = { repo.deleteCalendar(cal.id) }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Remove calendar",
                                                        tint = MaterialTheme.colorScheme.error,
                                                    )
                                                }
                                            }
                                        } else null,
                                        index = idx,
                                        count = calendars.size,
                                    )
                                }
                            }
                        }
                    }

                    // ICS Backup & Import
                    item(key = "ics_backup") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GraphiumSectionHeader(title = "IMPORT & BACKUP (.ICS)")
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                GraphiumSegmentedRow(
                                    title = "Import from .ics file",
                                    subtitle = "Add events from an iCalendar invite or backup",
                                    icon = Icons.Rounded.Download,
                                    tone = GraphiumTone.PRIMARY,
                                    showChevron = true,
                                    index = 0,
                                    count = 2,
                                    onClick = {
                                        importIcsLauncher.launch(arrayOf("text/calendar", "text/plain", "*/*"))
                                    },
                                )
                                GraphiumSegmentedRow(
                                    title = "Export all events to .ics",
                                    subtitle = "Save a standard portable calendar backup",
                                    icon = Icons.Rounded.Upload,
                                    tone = GraphiumTone.TERTIARY,
                                    showChevron = true,
                                    index = 1,
                                    count = 2,
                                    onClick = {
                                        exportIcsLauncher.launch("calendar_backup.ics")
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showAddCalendarDialog) {
            var name by remember { mutableStateOf("") }
            var type by remember { mutableStateOf(AccountType.LOCAL) }
            val palette = remember {
                listOf(0xFF0EA5E9.toInt(), 0xFF10B981.toInt(), 0xFFD81B60.toInt(), 0xFF8B5CF6.toInt(), 0xFFF97316.toInt())
            }
            var colorIdx by remember { mutableIntStateOf(calendars.size % palette.size) }

            AlertDialog(
                onDismissRequest = { showAddCalendarDialog = false },
                shape = RoundedCornerShape(28.dp),
                title = { Text("New Calendar", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Calendar name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AccountType.entries.forEach { t ->
                                GraphiumFilterPill(
                                    label = t.label,
                                    selected = type == t,
                                    onClick = { type = t },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            palette.forEachIndexed { idx, c ->
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(c))
                                        .clickable { colorIdx = idx },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (idx == colorIdx) {
                                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val trimmed = name.trim()
                            if (trimmed.isNotEmpty()) {
                                repo.saveCalendar(
                                    CalendarAccount(
                                        name = trimmed,
                                        colorInt = palette[colorIdx],
                                        accountType = type,
                                        isPrivate = type == AccountType.LOCAL,
                                        accessLevel = AccessLevel.OWNER,
                                    )
                                )
                                showAddCalendarDialog = false
                            }
                        },
                        shape = RoundedCornerShape(50),
                    ) {
                        Text("Create")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddCalendarDialog = false }) { Text("Cancel") }
                },
            )
        }
    }
}
