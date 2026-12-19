package com.graphium.calendar.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.graphium.calendar.model.CalendarAccount
import com.graphium.calendar.model.CalendarEvent
import com.graphium.calendar.model.EventCategory
import com.graphium.calendar.model.EventFilter
import com.graphium.calendar.model.EventOccurrence
import com.graphium.calendar.model.EventPriority
import com.graphium.calendar.ui.compose.components.EventOccurrenceCard
import com.graphium.calendar.ui.compose.components.GraphiumCircularIconButton
import com.graphium.calendar.ui.compose.components.GraphiumEmptyStateCard
import com.graphium.calendar.ui.compose.components.GraphiumFilterPill
import com.graphium.calendar.ui.compose.components.GraphiumSearchInputBar
import com.graphium.calendar.ui.compose.components.GraphiumSegmentedRow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun EventDetailModalSheet(
    event: CalendarEvent,
    calendar: CalendarAccount?,
    hidePrivateDetails: Boolean,
    onDismiss: () -> Unit,
    onJoinMeeting: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val accent = Color(event.colorOverride ?: calendar?.colorInt ?: event.category.defaultColor)
    val masked = event.isPrivate && hidePrivateDetails
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault()) }
    val timeFmt = remember { DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()) }
    val startZ = event.startZoned()
    val endZ = event.endZoned()

    val timeSummary = if (event.isAllDay) {
        if (startZ.toLocalDate() == endZ.toLocalDate()) {
            "${startZ.format(dateFmt)} • All day"
        } else {
            "${startZ.format(dateFmt)} – ${endZ.format(dateFmt)} • Multi-day"
        }
    } else {
        val base = "${startZ.format(dateFmt)} • ${startZ.format(timeFmt)} – ${endZ.format(timeFmt)}"
        if (event.timeZoneId != ZoneId.systemDefault().id) {
            "$base\nTime Zone: ${event.timeZoneId} (${event.startZoned(event.eventTimeZone()).format(timeFmt)})"
        } else base
    }

    val badges = buildList {
        add(calendar?.name ?: "Calendar")
        add(event.category.label)
        if (event.recurrenceRule.rruleValue != null) add(event.recurrenceRule.label)
        if (event.isPrivate) add("Private")
        if (event.persistentAlert) add("Persistent Alert")
    }

    val infoRows = if (masked) {
        listOf("Privacy" to "Private details are hidden. You can reveal them in Settings.")
    } else {
        buildList {
            if (event.location.isNotBlank()) add("Location" to event.location)
            if (event.remindersMinutes.isNotEmpty()) {
                add("Reminders" to event.remindersMinutes.joinToString(", ") { "${it}m before" })
            }
            if (event.attendees.isNotEmpty()) add("Attendees" to event.attendees.joinToString(", "))
            if (event.description.isNotBlank()) add("Description" to event.description)
            if (event.notes.isNotBlank() && event.notes != event.description) add("Notes" to event.notes)
            if (event.attachments.isNotEmpty()) add("Attachments" to event.attachments.joinToString(", "))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Text(
                    text = if (masked) "Private event" else event.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            Text(
                text = timeSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(
                text = badges.joinToString(" • "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )

            if (!masked && event.meetingLink.isNotBlank()) {
                Button(
                    onClick = { onJoinMeeting(event.meetingLink) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Videocam, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Join Video Meeting")
                }
            }

            if (infoRows.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    infoRows.forEachIndexed { idx, (k, v) ->
                        GraphiumSegmentedRow(
                            title = k,
                            subtitle = v,
                            index = idx,
                            count = infoRows.size,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = onEdit,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit")
                }
                FilledTonalButton(
                    onClick = onDelete,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarSearchModalSheet(
    hidePrivateDetails: Boolean,
    onSearch: (EventFilter) -> List<EventOccurrence>,
    onSelectEvent: (EventOccurrence) -> Unit,
    onJoinMeeting: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filterMeetings by remember { mutableStateOf(false) }
    var filterHighPriority by remember { mutableStateOf(false) }
    var filterWork by remember { mutableStateOf(false) }
    var filterHealth by remember { mutableStateOf(false) }
    var filterTravel by remember { mutableStateOf(false) }

    val results = remember(query, filterMeetings, filterHighPriority, filterWork, filterHealth, filterTravel) {
        val cats = mutableSetOf<EventCategory>()
        if (filterWork) {
            cats.add(EventCategory.WORK)
            cats.add(EventCategory.MEETING)
            cats.add(EventCategory.FOCUS)
        }
        if (filterHealth) cats.add(EventCategory.HEALTH)
        if (filterTravel) cats.add(EventCategory.TRAVEL)
        onSearch(
            EventFilter(
                query = query,
                categories = cats,
                minPriority = if (filterHighPriority) EventPriority.HIGH else null,
                onlyWithMeetingLink = filterMeetings,
            )
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Search Events",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            GraphiumSearchInputBar(
                query = query,
                onQueryChange = { query = it },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GraphiumFilterPill("Meetings", filterMeetings, { filterMeetings = !filterMeetings })
                GraphiumFilterPill("High Priority", filterHighPriority, { filterHighPriority = !filterHighPriority })
                GraphiumFilterPill("Work", filterWork, { filterWork = !filterWork })
                GraphiumFilterPill("Health", filterHealth, { filterHealth = !filterHealth })
                GraphiumFilterPill("Travel", filterTravel, { filterTravel = !filterTravel })
            }
            Text(
                text = "${results.size} match${if (results.size == 1) "" else "es"}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            if (results.isEmpty()) {
                GraphiumEmptyStateCard(
                    icon = Icons.Rounded.SearchOff,
                    title = "No matching events",
                    subtitle = "Try a different keyword or adjust filters.",
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    itemsIndexed(results, key = { idx, o -> "sr_${o.event.id}_${o.occurrenceStartMillis}_$idx" }) { idx, occ ->
                        EventOccurrenceCard(
                            occurrence = occ,
                            hidePrivateDetails = hidePrivateDetails,
                            index = idx,
                            count = results.size,
                            onClick = { onSelectEvent(occ) },
                            onJoinMeeting = onJoinMeeting,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GoToDateModalSheet(
    initialDate: LocalDate,
    firstDayOfWeek: DayOfWeek,
    onSelectDate: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val focusManager = LocalFocusManager.current
    val clampedInitialYear = initialDate.year.coerceIn(MIN_CALENDAR_YEAR, MAX_CALENDAR_YEAR)

    var selectedYear by remember { mutableIntStateOf(clampedInitialYear) }
    var yearText by remember { mutableStateOf(clampedInitialYear.toString()) }
    var selectedMonth by remember { mutableIntStateOf(initialDate.monthValue) }
    var selectedDay by remember { mutableIntStateOf(initialDate.dayOfMonth) }

    val yearMonth = remember(selectedYear, selectedMonth) { YearMonth.of(selectedYear, selectedMonth) }
    val daysInMonth = yearMonth.lengthOfMonth()
    val effectiveDay = selectedDay.coerceIn(1, daysInMonth)
    val chosenDate = remember(selectedYear, selectedMonth, effectiveDay) {
        LocalDate.of(selectedYear, selectedMonth, effectiveDay)
    }

    val previewFmt = remember { DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.getDefault()) }
    val daysOfWeek = remember(firstDayOfWeek) {
        val startIdx = firstDayOfWeek.value - 1
        (0..6).map { DayOfWeek.of(((startIdx + it) % 7) + 1) }
    }
    val yearRange = remember { (MIN_CALENDAR_YEAR..MAX_CALENDAR_YEAR).toList() }
    val yearListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (clampedInitialYear - MIN_CALENDAR_YEAR - 2).coerceAtLeast(0),
    )

    LaunchedEffect(selectedYear) {
        val targetIndex = (selectedYear - MIN_CALENDAR_YEAR - 2).coerceIn(0, yearRange.lastIndex)
        yearListState.animateScrollToItem(targetIndex)
    }

    fun updateYear(newYear: Int) {
        val clamped = newYear.coerceIn(MIN_CALENDAR_YEAR, MAX_CALENDAR_YEAR)
        selectedYear = clamped
        yearText = clamped.toString()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header + Today jump
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Go to Date",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = chosenDate.format(previewFmt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Surface(
                    onClick = {
                        updateYear(today.year)
                        selectedMonth = today.monthValue
                        selectedDay = today.dayOfMonth
                    },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Text(
                        text = "Today",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            // Year selector: arrows + direct numeric input + scrollable quick-year strip
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "YEAR",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GraphiumCircularIconButton(
                        icon = Icons.Rounded.ChevronLeft,
                        contentDescription = "Previous year",
                        onClick = { updateYear(selectedYear - 1) },
                    )
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(4)
                            yearText = digits
                            digits.toIntOrNull()?.let { parsed ->
                                if (parsed in MIN_CALENDAR_YEAR..MAX_CALENDAR_YEAR) {
                                    selectedYear = parsed
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        textStyle = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        ),
                        placeholder = {
                            Text(
                                text = "YYYY",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                val parsed = yearText.toIntOrNull()
                                updateYear(parsed ?: selectedYear)
                                focusManager.clearFocus()
                            },
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    GraphiumCircularIconButton(
                        icon = Icons.Rounded.ChevronRight,
                        contentDescription = "Next year",
                        onClick = { updateYear(selectedYear + 1) },
                    )
                }
                LazyRow(
                    state = yearListState,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(yearRange, key = { it }) { yr ->
                        val isSel = yr == selectedYear
                        val isCurr = yr == today.year
                        Surface(
                            onClick = { updateYear(yr) },
                            shape = RoundedCornerShape(50),
                            color = when {
                                isSel -> MaterialTheme.colorScheme.primary
                                isCurr -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = when {
                                isSel -> MaterialTheme.colorScheme.onPrimary
                                isCurr -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        ) {
                            Text(
                                text = yr.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSel || isCurr) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            // Month selector: 3 x 4 grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "MONTH",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val monthRows = remember { (1..12).chunked(4) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    monthRows.forEach { rowMonths ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            rowMonths.forEach { m ->
                                val isSel = m == selectedMonth
                                val isCurr = selectedYear == today.year && m == today.monthValue
                                val shortName = Month.of(m).getDisplayName(TextStyle.SHORT, Locale.getDefault())
                                Surface(
                                    onClick = { selectedMonth = m },
                                    shape = RoundedCornerShape(14.dp),
                                    color = when {
                                        isSel -> MaterialTheme.colorScheme.primary
                                        isCurr -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    contentColor = when {
                                        isSel -> MaterialTheme.colorScheme.onPrimary
                                        isCurr -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = shortName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSel || isCurr) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Mini month day preview grid so user can inspect weekday alignment & pick a day
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        daysOfWeek.forEach { dow ->
                            Text(
                                text = dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    val firstDay = yearMonth.atDay(1)
                    val shift = (firstDay.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
                    val cells = remember(yearMonth, firstDayOfWeek) {
                        List(shift) { null } + (1..daysInMonth).map { it }
                    }
                    val weeks = remember(cells) { cells.chunked(7) }
                    weeks.forEach { week ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (i in 0 until 7) {
                                val dayNum = week.getOrNull(i)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (dayNum != null) {
                                        val isSel = dayNum == effectiveDay
                                        val isTodayCell = selectedYear == today.year &&
                                            selectedMonth == today.monthValue &&
                                            dayNum == today.dayOfMonth
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSel -> MaterialTheme.colorScheme.primary
                                                        isTodayCell -> MaterialTheme.colorScheme.primaryContainer
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .clickable { selectedDay = dayNum },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = dayNum.toString(),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSel || isTodayCell) FontWeight.Bold else FontWeight.Medium,
                                                color = when {
                                                    isSel -> MaterialTheme.colorScheme.onPrimary
                                                    isTodayCell -> MaterialTheme.colorScheme.onPrimaryContainer
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onSelectDate(chosenDate) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1.5f),
                ) {
                    Text("Go to Date")
                }
            }
        }
    }
}
