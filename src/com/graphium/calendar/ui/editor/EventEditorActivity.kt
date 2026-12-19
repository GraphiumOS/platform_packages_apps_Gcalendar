package com.graphium.calendar.ui.editor

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.graphium.calendar.data.CalendarPreferences
import com.graphium.calendar.data.CalendarRepository
import com.graphium.calendar.data.ScheduleConflictHelper
import com.graphium.calendar.model.CalendarEvent
import com.graphium.calendar.model.EventCategory
import com.graphium.calendar.model.FreeSlot
import com.graphium.calendar.model.RecurrenceRule
import com.graphium.calendar.system.CalendarAppWidgetProvider
import com.graphium.calendar.system.LiveEventNotificationManager
import com.graphium.calendar.system.ReminderScheduler
import com.graphium.calendar.ui.compose.components.GraphiumExpressiveSwitch
import com.graphium.calendar.ui.compose.components.GraphiumFilterPill
import com.graphium.calendar.ui.compose.components.GraphiumSectionHeader
import com.graphium.calendar.ui.compose.components.GraphiumSegmentedRow
import com.graphium.calendar.ui.compose.components.GraphiumSubpageTopBar
import com.graphium.calendar.ui.compose.components.GraphiumTonalIconBadge
import com.graphium.calendar.ui.compose.components.GraphiumTone
import com.graphium.calendar.ui.compose.components.GraphiumTopGradientBackdrop
import com.graphium.calendar.ui.compose.theme.GraphiumCalendarTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

class EventEditorActivity : AppCompatActivity() {

    private lateinit var repository: CalendarRepository
    private lateinit var preferences: CalendarPreferences

    private var editingEventId by mutableLongStateOf(-1L)
    private var selectedCalendarId by mutableLongStateOf(1L)
    private var title by mutableStateOf("")
    private var isAllDay by mutableStateOf(false)
    private var startDate by mutableStateOf(LocalDate.now())
    private var endDate by mutableStateOf(LocalDate.now())
    private var startTime by mutableStateOf(LocalTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0))
    private var endTime by mutableStateOf(LocalTime.now().plusHours(2).withMinute(0).withSecond(0).withNano(0))
    private var timeZoneId by mutableStateOf(ZoneId.systemDefault().id)
    private var recurrenceRule by mutableStateOf(RecurrenceRule.NONE)
    private var category by mutableStateOf(EventCategory.PERSONAL)
    private var reminders by mutableStateOf(listOf(15))
    private var location by mutableStateOf("")
    private var meetingLink by mutableStateOf("")
    private var attendeesText by mutableStateOf("")
    private var notes by mutableStateOf("")
    private var isPrivate by mutableStateOf(false)
    private var persistentAlert by mutableStateOf(false)
    private var attachments by mutableStateOf<List<String>>(emptyList())

    private var conflictMessage by mutableStateOf<String?>(null)
    private var suggestedFreeSlot by mutableStateOf<FreeSlot?>(null)

    private val contactPicker = registerForActivityResult(
        ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val name = c.getString(0)
                        if (!name.isNullOrBlank()) {
                            val current = attendeesText.trim()
                            attendeesText = if (current.isBlank()) name else "$current, $name"
                        }
                    }
                }
            }.onFailure {
                Toast.makeText(this, "Could not read contact", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val attachmentPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val label = uri.lastPathSegment?.substringAfterLast('/') ?: "Attachment"
            attachments = attachments + label
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = CalendarRepository.getInstance(this)
        preferences = CalendarPreferences(this)
        selectedCalendarId = repository.calendars.value.firstOrNull()?.id ?: 1L

        initFromIntent()
        checkConflicts()

        setContent {
            GraphiumCalendarTheme(
                themeMode = preferences.themeMode,
                dynamicColor = preferences.dynamicColorEnabled,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    EventEditorScreen()
                }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun EventEditorScreen() {
        val dateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault()) }
        val timeFmt = remember { DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()) }
        val calendars = remember { repository.calendars.value }
        val activeCalendar = calendars.firstOrNull { it.id == selectedCalendarId }

        var moreExpanded by remember { mutableStateOf(false) }
        var showCalendarSheet by remember { mutableStateOf(false) }
        var showRecurrenceSheet by remember { mutableStateOf(false) }
        var showRemindersSheet by remember { mutableStateOf(false) }
        var showTimeZoneSheet by remember { mutableStateOf(false) }

        Box(modifier = Modifier.fillMaxSize()) {
            GraphiumTopGradientBackdrop(height = 200.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                GraphiumSubpageTopBar(
                    title = if (editingEventId > 0L) "Edit Event" else "New Event",
                    onBack = { finish() },
                    backIcon = Icons.Rounded.Close,
                    actions = {
                        Button(
                            onClick = { saveEventAndFinish() },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                        ) {
                            Text("Save", fontWeight = FontWeight.Bold)
                        }
                    },
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Event Title Input
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = { Text("Add event title") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Conflict Banner
                    AnimatedVisibility(visible = conflictMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                GraphiumTonalIconBadge(
                                    icon = Icons.Rounded.WarningAmber,
                                    tone = GraphiumTone.ERROR,
                                    size = 38.dp,
                                    iconSize = 20.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Schedule Conflict",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Text(
                                        text = conflictMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                    )
                                }
                                suggestedFreeSlot?.let { slot ->
                                    FilledTonalButton(
                                        onClick = {
                                            val durMin = Duration.between(startTime, endTime).toMinutes().coerceIn(30L, 180L)
                                            startDate = slot.date
                                            endDate = slot.date
                                            startTime = slot.startTime
                                            endTime = slot.startTime.plusMinutes(durMin)
                                            checkConflicts()
                                            Toast.makeText(this@EventEditorActivity, "Moved to ${slot.label}", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text(slot.label, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    // Date & Time Card
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        GraphiumSegmentedRow(
                            title = "All-day event",
                            icon = Icons.Rounded.AccessTime,
                            tone = GraphiumTone.PRIMARY,
                            index = 0,
                            count = 3,
                            onClick = {
                                isAllDay = !isAllDay
                                checkConflicts()
                            },
                            trailingContent = {
                                GraphiumExpressiveSwitch(
                                    checked = isAllDay,
                                    onCheckedChange = {
                                        isAllDay = it
                                        checkConflicts()
                                    },
                                )
                            },
                        )
                        GraphiumSegmentedRow(
                            title = "Starts",
                            subtitle = startDate.format(dateFmt),
                            index = 1,
                            count = 3,
                            onClick = { pickDate(isStart = true) },
                            trailingContent = {
                                if (!isAllDay) {
                                    FilledTonalButton(
                                        onClick = { pickTime(isStart = true) },
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) {
                                        Text(startTime.format(timeFmt))
                                    }
                                }
                            },
                        )
                        GraphiumSegmentedRow(
                            title = "Ends",
                            subtitle = endDate.format(dateFmt),
                            index = 2,
                            count = 3,
                            onClick = { pickDate(isStart = false) },
                            trailingContent = {
                                if (!isAllDay) {
                                    FilledTonalButton(
                                        onClick = { pickTime(isStart = false) },
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) {
                                        Text(endTime.format(timeFmt))
                                    }
                                }
                            },
                        )
                    }

                    // Category Pills
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Category", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                EventCategory.entries.forEach { cat ->
                                    GraphiumFilterPill(
                                        label = cat.label,
                                        selected = category == cat,
                                        leadingDotColor = Color(cat.defaultColor),
                                        onClick = { category = cat },
                                    )
                                }
                            }
                        }
                    }

                    // Calendar, Repeat, Reminders
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        GraphiumSegmentedRow(
                            title = "Calendar",
                            subtitle = activeCalendar?.name ?: "Calendar",
                            leadingContent = {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(activeCalendar?.colorInt ?: category.defaultColor)),
                                )
                            },
                            showChevron = true,
                            index = 0,
                            count = 3,
                            onClick = { showCalendarSheet = true },
                        )
                        GraphiumSegmentedRow(
                            title = "Repeat",
                            subtitle = recurrenceRule.label,
                            icon = Icons.Rounded.Repeat,
                            tone = GraphiumTone.SECONDARY,
                            showChevron = true,
                            index = 1,
                            count = 3,
                            onClick = { showRecurrenceSheet = true },
                        )
                        GraphiumSegmentedRow(
                            title = "Reminders",
                            subtitle = if (reminders.isEmpty()) "None" else reminders.joinToString(", ") { "${it}m before" },
                            icon = Icons.Rounded.NotificationsActive,
                            tone = GraphiumTone.TERTIARY,
                            showChevron = true,
                            index = 2,
                            count = 3,
                            onClick = { showRemindersSheet = true },
                        )
                    }

                    // Location, Attendees, Notes
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("Location") },
                        leadingIcon = { Icon(Icons.Rounded.LocationOn, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = attendeesText,
                        onValueChange = { attendeesText = it },
                        label = { Text("Attendees (comma-separated)") },
                        leadingIcon = { Icon(Icons.Rounded.People, null) },
                        trailingIcon = {
                            TextButton(
                                onClick = {
                                    runCatching { contactPicker.launch(null) }.onFailure {
                                        Toast.makeText(this@EventEditorActivity, "Contacts picker unavailable", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) { Text("Pick") }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Description / Notes") },
                        minLines = 3,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // More Options toggle
                    FilledTonalButton(
                        onClick = { moreExpanded = !moreExpanded },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = if (moreExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (moreExpanded) "Hide more options" else "More options (Time zone, Link, Privacy, Files)")
                    }

                    AnimatedVisibility(visible = moreExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = meetingLink,
                                onValueChange = { meetingLink = it },
                                label = { Text("Video Meeting Link") },
                                leadingIcon = { Icon(Icons.Rounded.Videocam, null) },
                                singleLine = true,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                GraphiumSegmentedRow(
                                    title = "Time Zone",
                                    subtitle = timeZoneId,
                                    icon = Icons.Rounded.Public,
                                    tone = GraphiumTone.PRIMARY,
                                    showChevron = true,
                                    index = 0,
                                    count = 4,
                                    onClick = { showTimeZoneSheet = true },
                                )
                                GraphiumSegmentedRow(
                                    title = "Private Event",
                                    subtitle = "Hide details when privacy masking is on",
                                    icon = Icons.Rounded.Lock,
                                    tone = GraphiumTone.SECONDARY,
                                    index = 1,
                                    count = 4,
                                    onClick = { isPrivate = !isPrivate },
                                    trailingContent = {
                                        GraphiumExpressiveSwitch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                                    },
                                )
                                GraphiumSegmentedRow(
                                    title = "Persistent Alert",
                                    subtitle = "Keep notification pinned until dismissed",
                                    icon = Icons.Rounded.NotificationsActive,
                                    tone = GraphiumTone.TERTIARY,
                                    index = 2,
                                    count = 4,
                                    onClick = { persistentAlert = !persistentAlert },
                                    trailingContent = {
                                        GraphiumExpressiveSwitch(checked = persistentAlert, onCheckedChange = { persistentAlert = it })
                                    },
                                )
                                GraphiumSegmentedRow(
                                    title = "Attachments",
                                    subtitle = if (attachments.isEmpty()) "Tap to attach a file" else attachments.joinToString(", "),
                                    icon = Icons.Rounded.AttachFile,
                                    tone = GraphiumTone.PRIMARY,
                                    showChevron = true,
                                    index = 3,
                                    count = 4,
                                    onClick = {
                                        runCatching { attachmentPicker.launch(arrayOf("*/*")) }.onFailure {
                                            Toast.makeText(this@EventEditorActivity, "File picker unavailable", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.size(20.dp))
                }
            }
        }

        // Calendar picker sheet
        if (showCalendarSheet) {
            ModalBottomSheet(
                onDismissRequest = { showCalendarSheet = false },
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Select Calendar", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        calendars.forEachIndexed { idx, cal ->
                            val isSel = cal.id == selectedCalendarId
                            GraphiumSegmentedRow(
                                title = cal.name,
                                selected = isSel,
                                leadingContent = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(cal.colorInt)),
                                    )
                                },
                                trailingContent = if (isSel) {
                                    { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                index = idx,
                                count = calendars.size,
                                onClick = {
                                    selectedCalendarId = cal.id
                                    showCalendarSheet = false
                                },
                            )
                        }
                    }
                }
            }
        }

        // Recurrence sheet
        if (showRecurrenceSheet) {
            val rules = RecurrenceRule.entries
            ModalBottomSheet(
                onDismissRequest = { showRecurrenceSheet = false },
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Repeat", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        rules.forEachIndexed { idx, rule ->
                            val isSel = rule == recurrenceRule
                            GraphiumSegmentedRow(
                                title = rule.label,
                                selected = isSel,
                                trailingContent = if (isSel) {
                                    { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                index = idx,
                                count = rules.size,
                                onClick = {
                                    recurrenceRule = rule
                                    showRecurrenceSheet = false
                                },
                            )
                        }
                    }
                }
            }
        }

        // Reminders multi-select sheet
        if (showRemindersSheet) {
            val options = remember {
                listOf(
                    0 to "At start",
                    5 to "5 min before",
                    10 to "10 min before",
                    15 to "15 min before",
                    30 to "30 min before",
                    60 to "1 hour before",
                    1440 to "1 day before",
                )
            }
            ModalBottomSheet(
                onDismissRequest = { showRemindersSheet = false },
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Reminders", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        options.forEachIndexed { idx, (mins, label) ->
                            val isSel = mins in reminders
                            GraphiumSegmentedRow(
                                title = label,
                                selected = isSel,
                                trailingContent = if (isSel) {
                                    { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                index = idx,
                                count = options.size,
                                onClick = {
                                    reminders = if (isSel) reminders - mins else (reminders + mins).distinct().sortedDescending()
                                },
                            )
                        }
                    }
                }
            }
        }

        // Time Zone sheet
        if (showTimeZoneSheet) {
            val zones = remember {
                listOf(
                    ZoneId.systemDefault().id,
                    "UTC",
                    "America/New_York",
                    "America/Los_Angeles",
                    "Europe/London",
                    "Europe/Berlin",
                    "Asia/Kolkata",
                    "Asia/Tokyo",
                    "Australia/Sydney",
                ).distinct()
            }
            ModalBottomSheet(
                onDismissRequest = { showTimeZoneSheet = false },
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Event Time Zone", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        zones.forEachIndexed { idx, tz ->
                            val isSel = tz == timeZoneId
                            GraphiumSegmentedRow(
                                title = tz,
                                selected = isSel,
                                trailingContent = if (isSel) {
                                    { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                index = idx,
                                count = zones.size,
                                onClick = {
                                    timeZoneId = tz
                                    showTimeZoneSheet = false
                                    checkConflicts()
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun pickDate(isStart: Boolean) {
        val current = if (isStart) startDate else endDate
        DatePickerDialog(this, { _, y, m, d ->
            val picked = LocalDate.of(y, m + 1, d)
            if (isStart) {
                startDate = picked
                if (endDate.isBefore(startDate)) endDate = startDate
            } else {
                endDate = if (picked.isBefore(startDate)) startDate else picked
            }
            checkConflicts()
        }, current.year, current.monthValue - 1, current.dayOfMonth).show()
    }

    private fun pickTime(isStart: Boolean) {
        val current = if (isStart) startTime else endTime
        TimePickerDialog(this, { _, h, min ->
            val picked = LocalTime.of(h, min)
            if (isStart) {
                startTime = picked
                if (startDate == endDate && !endTime.isAfter(startTime)) {
                    endTime = startTime.plusHours(1)
                }
            } else {
                endTime = picked
            }
            checkConflicts()
        }, current.hour, current.minute, false).show()
    }

    private fun initFromIntent() {
        editingEventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)

        if (editingEventId <= 0L && intent.action == Intent.ACTION_EDIT) {
            val uriEventId = intent.data?.lastPathSegment?.toLongOrNull()
            if (uriEventId != null) {
                val matched = repository.getEventById(uriEventId)
                    ?: repository.events.value.firstOrNull { it.uid == "sys-cal-$uriEventId" }
                if (matched != null) editingEventId = matched.id
            }
        }

        if (editingEventId > 0L) {
            val ev = repository.getEventById(editingEventId)
            if (ev != null) {
                selectedCalendarId = ev.calendarId
                val sz = ev.startZoned()
                val ez = ev.endZoned()
                startDate = sz.toLocalDate()
                endDate = ez.toLocalDate()
                startTime = sz.toLocalTime()
                endTime = ez.toLocalTime()
                timeZoneId = ev.timeZoneId
                recurrenceRule = ev.recurrenceRule
                category = ev.category
                reminders = ev.remindersMinutes
                attachments = ev.attachments
                title = ev.title
                isAllDay = ev.isAllDay
                location = ev.location
                meetingLink = ev.meetingLink
                attendeesText = ev.attendees.joinToString(", ")
                notes = ev.notes.ifBlank { ev.description }
                isPrivate = ev.isPrivate
                persistentAlert = ev.persistentAlert
                return
            }
        }

        if (intent.action == Intent.ACTION_INSERT || intent.action == Intent.ACTION_EDIT) {
            intent.getStringExtra(CalendarContract.Events.TITLE)?.let { title = it }
            intent.getStringExtra(CalendarContract.Events.DESCRIPTION)?.let { notes = it }
            intent.getStringExtra(CalendarContract.Events.EVENT_LOCATION)?.let { location = it }
            if (intent.hasExtra(CalendarContract.EXTRA_EVENT_ALL_DAY)) {
                isAllDay = intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
            }
            intent.getStringExtra(CalendarContract.Events.EVENT_TIMEZONE)?.let { tz ->
                runCatching { ZoneId.of(tz) }.onSuccess { timeZoneId = it.id }
            }
            val zone = runCatching { ZoneId.of(timeZoneId) }.getOrDefault(ZoneId.systemDefault())
            val beginMs = intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1L)
            val endMs = intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1L)
            if (beginMs > 0L) {
                val startZ = Instant.ofEpochMilli(beginMs).atZone(zone)
                startDate = startZ.toLocalDate()
                startTime = startZ.toLocalTime().withSecond(0).withNano(0)
                if (endMs > beginMs) {
                    val endZ = Instant.ofEpochMilli(endMs).atZone(zone)
                    endDate = endZ.toLocalDate()
                    endTime = endZ.toLocalTime().withSecond(0).withNano(0)
                } else {
                    endDate = startDate
                    endTime = startTime.plusHours(1)
                }
            }
            intent.getStringExtra(CalendarContract.Events.RRULE)?.uppercase(Locale.US)?.let { rrule ->
                recurrenceRule = RecurrenceRule.fromRrule(rrule)
            }
            val attendeeEmails = intent.getStringArrayExtra(Intent.EXTRA_EMAIL)?.toList()
                ?: intent.getStringExtra(Intent.EXTRA_EMAIL)
                    ?.split(',', ';')
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
            if (!attendeeEmails.isNullOrEmpty()) {
                attendeesText = attendeeEmails.joinToString(", ")
            }
            return
        }

        intent.getStringExtra(EXTRA_DATE_ISO)?.let { iso ->
            runCatching {
                startDate = LocalDate.parse(iso)
                endDate = startDate
            }
        }
        val hourExtra = intent.getIntExtra(EXTRA_START_HOUR, -1)
        if (hourExtra in 0..23) {
            startTime = LocalTime.of(hourExtra, 0)
            endTime = startTime.plusHours(1)
        }
    }

    private fun checkConflicts() {
        if (isAllDay) {
            conflictMessage = null
            suggestedFreeSlot = null
            return
        }
        val zone = runCatching { ZoneId.of(timeZoneId) }.getOrDefault(ZoneId.systemDefault())
        val startMillis = startDate.atTime(startTime).atZone(zone).toInstant().toEpochMilli()
        val endMillis = endDate.atTime(endTime).atZone(zone).toInstant().toEpochMilli()
        val dayOcc = repository.getOccurrencesInRange(startDate, startDate)
        val conflicts = ScheduleConflictHelper.detectConflicts(dayOcc, startMillis, endMillis, editingEventId)

        if (conflicts.isEmpty()) {
            conflictMessage = null
            suggestedFreeSlot = null
        } else {
            conflictMessage = "Overlaps with \"${conflicts.first().event.title}\""
            val durMin = ((endMillis - startMillis) / 60_000L).coerceIn(30L, 180L)
            suggestedFreeSlot = ScheduleConflictHelper.findFreeSlots(
                date = startDate,
                dayOccurrences = dayOcc,
                requiredMinutes = durMin,
                workStartHour = preferences.workStartHour,
                workEndHour = preferences.workEndHour,
                excludeEventId = editingEventId,
            ).firstOrNull()
        }
    }

    private fun saveEventAndFinish() {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            Toast.makeText(this, "Please enter an event title", Toast.LENGTH_SHORT).show()
            return
        }

        val zone = runCatching { ZoneId.of(timeZoneId) }.getOrDefault(ZoneId.systemDefault())
        val startMillis = if (isAllDay) {
            startDate.atStartOfDay(zone).toInstant().toEpochMilli()
        } else {
            startDate.atTime(startTime).atZone(zone).toInstant().toEpochMilli()
        }
        var endMillis = if (isAllDay) {
            endDate.atTime(23, 59).atZone(zone).toInstant().toEpochMilli()
        } else {
            endDate.atTime(endTime).atZone(zone).toInstant().toEpochMilli()
        }
        if (endMillis <= startMillis) {
            endMillis = startMillis + 3_600_000L
        }

        val attendees = attendeesText.split(',').map { it.trim() }.filter { it.isNotBlank() }
        val existing = if (editingEventId > 0L) repository.getEventById(editingEventId) else null
        val notesText = notes.trim()

        val event = CalendarEvent(
            id = existing?.id ?: 0L,
            uid = existing?.uid ?: UUID.randomUUID().toString(),
            calendarId = selectedCalendarId,
            title = cleanTitle,
            description = notesText,
            location = location.trim(),
            meetingLink = meetingLink.trim(),
            startEpochMillis = startMillis,
            endEpochMillis = endMillis,
            isAllDay = isAllDay,
            timeZoneId = timeZoneId,
            recurrenceRule = recurrenceRule,
            category = category,
            isPrivate = isPrivate,
            remindersMinutes = reminders.distinct().sortedDescending(),
            persistentAlert = persistentAlert,
            notes = notesText,
            attachments = attachments,
            attendees = attendees,
        )

        val savedId = repository.saveEvent(event)
        val savedEvent = event.copy(id = savedId)
        ReminderScheduler.scheduleEventReminders(this, savedEvent)
        CalendarAppWidgetProvider.requestWidgetUpdate(this)
        LiveEventNotificationManager.updateLiveNotification(this)

        Toast.makeText(this, "Saved \"$cleanTitle\"", Toast.LENGTH_SHORT).show()
        finish()
    }

    companion object {
        private const val EXTRA_EVENT_ID = "extra_event_id"
        private const val EXTRA_DATE_ISO = "extra_date_iso"
        private const val EXTRA_START_HOUR = "extra_start_hour"

        fun createNewIntent(
            context: Context,
            date: LocalDate = LocalDate.now(),
            startHour: Int = -1,
        ): Intent = Intent(context, EventEditorActivity::class.java).apply {
            putExtra(EXTRA_DATE_ISO, date.toString())
            putExtra(EXTRA_START_HOUR, startHour)
        }

        fun createEditIntent(context: Context, eventId: Long): Intent =
            Intent(context, EventEditorActivity::class.java).apply {
                putExtra(EXTRA_EVENT_ID, eventId)
            }
    }
}
