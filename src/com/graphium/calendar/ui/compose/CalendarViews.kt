package com.graphium.calendar.ui.compose

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.graphium.calendar.model.EventOccurrence
import com.graphium.calendar.model.EventPriority
import com.graphium.calendar.model.HabitItem
import com.graphium.calendar.model.TaskItem
import com.graphium.calendar.ui.compose.components.EventOccurrenceCard
import com.graphium.calendar.ui.compose.components.GraphiumCircularIconButton
import com.graphium.calendar.ui.compose.components.GraphiumEmptyStateCard
import com.graphium.calendar.ui.compose.components.GraphiumFilterPill
import com.graphium.calendar.ui.compose.components.GraphiumSectionHeader
import com.graphium.calendar.ui.compose.components.GraphiumSegmentedRow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

internal const val MIN_CALENDAR_YEAR = 1000
internal const val MAX_CALENDAR_YEAR = 2999
private const val MONTH_PAGE_COUNT = (MAX_CALENDAR_YEAR - MIN_CALENDAR_YEAR + 1) * 12
private const val YEAR_PAGE_COUNT = MAX_CALENDAR_YEAR - MIN_CALENDAR_YEAR + 1
private val BASE_CALENDAR_DATE: LocalDate = LocalDate.of(MIN_CALENDAR_YEAR, 1, 1)
private val DAY_PAGE_COUNT: Int =
    ChronoUnit.DAYS.between(BASE_CALENDAR_DATE, LocalDate.of(MAX_CALENDAR_YEAR + 1, 1, 1)).toInt()

private fun yearMonthToPage(ym: YearMonth): Int =
    ((ym.year - MIN_CALENDAR_YEAR) * 12 + (ym.monthValue - 1)).coerceIn(0, MONTH_PAGE_COUNT - 1)

private fun pageToYearMonth(page: Int): YearMonth =
    YearMonth.of(MIN_CALENDAR_YEAR + page / 12, (page % 12) + 1)

private fun dateToDayPage(date: LocalDate): Int =
    ChronoUnit.DAYS.between(BASE_CALENDAR_DATE, date).toInt().coerceIn(0, DAY_PAGE_COUNT - 1)

private fun dayPageToDate(page: Int): LocalDate =
    BASE_CALENDAR_DATE.plusDays(page.toLong())

private fun weekStartFor(date: LocalDate, firstDayOfWeek: DayOfWeek): LocalDate {
    val diff = (date.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    return date.minusDays(diff.toLong())
}

private fun yearToPage(year: Int): Int =
    (year - MIN_CALENDAR_YEAR).coerceIn(0, YEAR_PAGE_COUNT - 1)

private fun pageToYear(page: Int): Int = MIN_CALENDAR_YEAR + page

private val fullDayHeaderFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
private val monthTitleFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
private val taskDueFmt = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())

private fun orderedDaysOfWeek(firstDay: DayOfWeek): List<DayOfWeek> {
    val startIdx = firstDay.value - 1
    return (0..6).map { DayOfWeek.of(((startIdx + it) % 7) + 1) }
}

// ============================================================================
// 1. MONTH VIEW (Interactive Calendar Grid + Selected Day Schedule & Tasks)
// ============================================================================

@Composable
fun MonthViewContent(
    visibleMonth: YearMonth,
    selectedDate: LocalDate,
    firstDayOfWeek: DayOfWeek,
    occurrencesRevision: Any,
    getOccurrencesInRange: (LocalDate, LocalDate) -> List<EventOccurrence>,
    selectedDayTasks: List<TaskItem>,
    hidePrivateDetails: Boolean,
    onChangeMonth: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenDatePicker: () -> Unit,
    onEventClick: (EventOccurrence) -> Unit,
    onJoinMeeting: (String) -> Unit,
    onToggleTask: (Long) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val daysOfWeek = remember(firstDayOfWeek) { orderedDaysOfWeek(firstDayOfWeek) }
    val selectedOccurrences = remember(selectedDate, occurrencesRevision) {
        getOccurrencesInRange(selectedDate, selectedDate)
    }

    val pagerState = rememberPagerState(
        initialPage = yearMonthToPage(visibleMonth),
        pageCount = { MONTH_PAGE_COUNT },
    )
    val latestVisibleMonth by rememberUpdatedState(visibleMonth)

    LaunchedEffect(visibleMonth) {
        val target = yearMonthToPage(visibleMonth)
        if (pagerState.currentPage != target && pagerState.targetPage != target) {
            if (abs(pagerState.currentPage - target) == 1) {
                pagerState.animateScrollToPage(target)
            } else {
                pagerState.scrollToPage(target)
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val settledMonth = pageToYearMonth(page)
                if (settledMonth != latestVisibleMonth) {
                    onChangeMonth(settledMonth)
                }
            }
    }

    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Swipeable Month Grid Card
        item(key = "month_grid_card") {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 16.dp),
                pageSpacing = 12.dp,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val pageMonth = remember(page) { pageToYearMonth(page) }
                val pageOccurrencesByDate = remember(pageMonth, occurrencesRevision) {
                    val start = pageMonth.atDay(1).minusDays(7)
                    val end = pageMonth.atEndOfMonth().plusDays(14)
                    getOccurrencesInRange(start, end).groupBy { it.occurrenceDate }
                }
                val gridCells = remember(pageMonth, firstDayOfWeek) {
                    val firstOfMonth = pageMonth.atDay(1)
                    val shift = (firstOfMonth.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
                    val gridStart = firstOfMonth.minusDays(shift.toLong())
                    (0 until 42).map { gridStart.plusDays(it.toLong()) }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Month navigation row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GraphiumCircularIconButton(
                                icon = Icons.Rounded.ChevronLeft,
                                contentDescription = "Previous month",
                                onClick = {
                                    if (page > 0) onChangeMonth(pageMonth.minusMonths(1))
                                },
                                size = 34.dp,
                            )
                            Surface(
                                onClick = onOpenDatePicker,
                                shape = RoundedCornerShape(50),
                                color = Color.Transparent,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = pageMonth.format(monthTitleFmt),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Go to date",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            GraphiumCircularIconButton(
                                icon = Icons.Rounded.ChevronRight,
                                contentDescription = "Next month",
                                onClick = {
                                    if (page < MONTH_PAGE_COUNT - 1) onChangeMonth(pageMonth.plusMonths(1))
                                },
                                size = 34.dp,
                            )
                        }

                        // Weekday headers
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

                        // 6 weeks x 7 days
                        val weeks = remember(gridCells) { gridCells.chunked(7) }
                        weeks.forEach { week ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                week.forEach { date ->
                                    val inMonth = date.month == pageMonth.month
                                    val isToday = date == today
                                    val isSelected = date == selectedDate
                                    val dayEvents = pageOccurrencesByDate[date].orEmpty()

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onSelectDate(date) }
                                            .padding(vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSelected -> MaterialTheme.colorScheme.primary
                                                        isToday -> MaterialTheme.colorScheme.primaryContainer
                                                        else -> Color.Transparent
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = date.dayOfMonth.toString(),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                                    isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                                    inMonth -> MaterialTheme.colorScheme.onSurface
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                },
                                            )
                                        }

                                        // Up to 3 color dots
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier.height(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            dayEvents.take(3).forEach { occ ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(occ.displayColor)),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected Day Events Header
        item(key = "selected_day_hdr") {
            val dayLabel = when (selectedDate) {
                today -> "TODAY • ${selectedDate.format(fullDayHeaderFmt).uppercase()}"
                today.plusDays(1) -> "TOMORROW • ${selectedDate.format(fullDayHeaderFmt).uppercase()}"
                else -> selectedDate.format(fullDayHeaderFmt).uppercase()
            }
            GraphiumSectionHeader(
                title = dayLabel,
                trailing = {
                    Text(
                        text = "${selectedOccurrences.size} event${if (selectedOccurrences.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
        }

        if (selectedOccurrences.isEmpty() && selectedDayTasks.isEmpty()) {
            item(key = "empty_day") {
                GraphiumEmptyStateCard(
                    icon = Icons.Rounded.EventAvailable,
                    title = "Clear schedule",
                    subtitle = "No events or tasks scheduled for ${selectedDate.format(fullDayHeaderFmt)}.",
                )
            }
        } else {
            if (selectedOccurrences.isNotEmpty()) {
                itemsIndexed(
                    selectedOccurrences,
                    key = { idx, occ -> "m_${occ.event.id}_${occ.occurrenceStartMillis}_$idx" },
                ) { idx, occ ->
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        EventOccurrenceCard(
                            occurrence = occ,
                            hidePrivateDetails = hidePrivateDetails,
                            index = idx,
                            count = selectedOccurrences.size,
                            onClick = { onEventClick(occ) },
                            onJoinMeeting = onJoinMeeting,
                        )
                    }
                }
            }

            if (selectedDayTasks.isNotEmpty()) {
                item(key = "day_tasks_hdr") {
                    GraphiumSectionHeader(title = "TASKS DUE")
                }
                itemsIndexed(selectedDayTasks, key = { _, t -> "dt_${t.id}" }) { idx, task ->
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        GraphiumSegmentedRow(
                            title = task.title,
                            subtitle = task.priority.label + if (task.notes.isNotBlank()) " • ${task.notes}" else "",
                            index = idx,
                            count = selectedDayTasks.size,
                            onClick = { onToggleTask(task.id) },
                            leadingContent = {
                                Icon(
                                    imageVector = if (task.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Toggle task",
                                    tint = if (task.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 2. AGENDA VIEW (Chronological 60-Day Feed Grouped by Date)
// ============================================================================

@Composable
fun AgendaViewContent(
    anchorDate: LocalDate,
    occurrences: List<EventOccurrence>,
    hidePrivateDetails: Boolean,
    onEventClick: (EventOccurrence) -> Unit,
    onJoinMeeting: (String) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val grouped = remember(occurrences) {
        occurrences.groupBy { it.occurrenceDate }.toSortedMap()
    }
    val listState = rememberLazyListState()

    if (grouped.isEmpty()) {
        GraphiumEmptyStateCard(
            icon = Icons.Rounded.EventAvailable,
            title = "Nothing upcoming",
            subtitle = "No events scheduled in the next 60 days from ${anchorDate.format(fullDayHeaderFmt)}.",
        )
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        grouped.forEach { (date, dayList) ->
            item(key = "ag_hdr_$date") {
                val label = when (date) {
                    today -> "TODAY • ${date.format(fullDayHeaderFmt).uppercase()}"
                    today.plusDays(1) -> "TOMORROW • ${date.format(fullDayHeaderFmt).uppercase()}"
                    else -> date.format(fullDayHeaderFmt).uppercase()
                }
                Spacer(Modifier.height(10.dp))
                GraphiumSectionHeader(title = label)
                Spacer(Modifier.height(4.dp))
            }
            itemsIndexed(
                dayList,
                key = { idx, occ -> "ag_${occ.event.id}_${occ.occurrenceStartMillis}_$idx" },
            ) { idx, occ ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    EventOccurrenceCard(
                        occurrence = occ,
                        hidePrivateDetails = hidePrivateDetails,
                        index = idx,
                        count = dayList.size,
                        onClick = { onEventClick(occ) },
                        onJoinMeeting = onJoinMeeting,
                    )
                }
            }
        }
    }
}

// ============================================================================
// 3. DAY VIEW (7-Day Strip + All-Day Row + 24-Hour Visual Timeline)
// ============================================================================

@Composable
fun DayViewContent(
    selectedDate: LocalDate,
    occurrencesRevision: Any,
    getOccurrencesInRange: (LocalDate, LocalDate) -> List<EventOccurrence>,
    hidePrivateDetails: Boolean,
    onSelectDate: (LocalDate) -> Unit,
    onEventClick: (EventOccurrence) -> Unit,
    onCreateAtHour: (LocalDate, Int) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val stripDays = remember(selectedDate) {
        val start = selectedDate.minusDays(3)
        (0..6).map { start.plusDays(it.toLong()) }
    }

    val pagerState = rememberPagerState(
        initialPage = dateToDayPage(selectedDate),
        pageCount = { DAY_PAGE_COUNT },
    )
    val latestSelectedDate by rememberUpdatedState(selectedDate)

    LaunchedEffect(selectedDate) {
        val target = dateToDayPage(selectedDate)
        if (pagerState.currentPage != target && pagerState.targetPage != target) {
            if (abs(pagerState.currentPage - target) <= 3) {
                pagerState.animateScrollToPage(target)
            } else {
                pagerState.scrollToPage(target)
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val settledDate = dayPageToDate(page)
                if (settledDate != latestSelectedDate) {
                    onSelectDate(settledDate)
                }
            }
    }

    val hourHeight = 64.dp

    Column(modifier = Modifier.fillMaxSize()) {
        // 7-day selector strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            stripDays.forEach { day ->
                val isSel = day == selectedDate
                val isToday = day == today
                Surface(
                    onClick = { onSelectDate(day) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    color = when {
                        isSel -> MaterialTheme.colorScheme.primary
                        isToday -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainer
                    },
                    contentColor = when {
                        isSel -> MaterialTheme.colorScheme.onPrimary
                        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            text = day.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { page ->
            val pageDate = remember(page) { dayPageToDate(page) }
            val pageOccurrences = remember(pageDate, occurrencesRevision) {
                getOccurrencesInRange(pageDate, pageDate)
            }
            val allDayEvents = remember(pageOccurrences) { pageOccurrences.filter { it.event.isAllDay } }
            val timedEvents = remember(pageOccurrences) { pageOccurrences.filter { !it.event.isAllDay } }
            val scrollState = rememberScrollState()

            LaunchedEffect(Unit) {
                val targetHour = (LocalTime.now().hour - 1).coerceIn(0, 18)
                scrollState.scrollTo((targetHour * 64 * 2.5f).toInt())
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // All-day chips
                if (allDayEvents.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(allDayEvents, key = { "ad_${it.event.id}" }) { occ ->
                            val title = if (occ.event.isPrivate && hidePrivateDetails) "Private event" else occ.event.title
                            Surface(
                                onClick = { onEventClick(occ) },
                                shape = RoundedCornerShape(50),
                                color = Color(occ.displayColor).copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, Color(occ.displayColor)),
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                // 24-hour visual timeline
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(bottom = 128.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(hourHeight * 24),
                    ) {
                        // Hourly grid lines & tap-to-create slots
                        Column(modifier = Modifier.fillMaxSize()) {
                            for (h in 0 until 24) {
                                val label = when {
                                    h == 0 -> "12 AM"
                                    h < 12 -> "$h AM"
                                    h == 12 -> "12 PM"
                                    else -> "${h - 12} PM"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(hourHeight)
                                        .clickable { onCreateAtHour(pageDate, h) }
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(48.dp),
                                    )
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(top = 6.dp),
                                    )
                                }
                            }
                        }

                        // Current time line (if viewing today)
                        if (pageDate == today) {
                            val now = LocalTime.now()
                            val nowMinutes = now.hour * 60 + now.minute
                            val topOffset = hourHeight * (nowMinutes / 60f)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = topOffset)
                                    .padding(start = 54.dp, end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(2.dp)
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                        }

                        // Timed event blocks
                        timedEvents.forEach { occ ->
                            val sz = occ.startZoned().toLocalTime()
                            val ez = occ.endZoned().toLocalTime()
                            val startMin = sz.hour * 60 + sz.minute
                            val endMin = (ez.hour * 60 + ez.minute).coerceAtLeast(startMin + 30)
                            val topDp = hourHeight * (startMin / 60f)
                            val blockHeight = (hourHeight * ((endMin - startMin) / 60f)).coerceAtLeast(36.dp)
                            val accent = Color(occ.displayColor)
                            val title = if (occ.event.isPrivate && hidePrivateDetails) "Private event" else occ.event.title

                            Surface(
                                onClick = { onEventClick(occ) },
                                shape = RoundedCornerShape(16.dp),
                                color = accent.copy(alpha = 0.22f),
                                border = BorderStroke(1.2.dp, accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 64.dp, end = 16.dp)
                                    .offset(y = topDp)
                                    .height(blockHeight),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (blockHeight >= 48.dp && occ.event.location.isNotBlank() && !(occ.event.isPrivate && hidePrivateDetails)) {
                                        Text(
                                            text = occ.event.location,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 4. WEEK VIEW (7-Column Visual Hourly Timeline)
// ============================================================================

@Composable
fun WeekViewContent(
    selectedDate: LocalDate,
    firstDayOfWeek: DayOfWeek,
    occurrencesRevision: Any,
    getOccurrencesInRange: (LocalDate, LocalDate) -> List<EventOccurrence>,
    hidePrivateDetails: Boolean,
    onSelectDate: (LocalDate) -> Unit,
    onEventClick: (EventOccurrence) -> Unit,
    onCreateAtHour: (LocalDate, Int) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val baseWeekStart = remember(firstDayOfWeek) { weekStartFor(BASE_CALENDAR_DATE, firstDayOfWeek) }
    val endWeekStart = remember(firstDayOfWeek) {
        weekStartFor(LocalDate.of(MAX_CALENDAR_YEAR, 12, 31), firstDayOfWeek)
    }
    val weekPageCount = remember(baseWeekStart, endWeekStart) {
        (ChronoUnit.WEEKS.between(baseWeekStart, endWeekStart).toInt() + 1).coerceAtLeast(1)
    }

    fun dateToWeekPage(date: LocalDate): Int =
        ChronoUnit.WEEKS.between(baseWeekStart, weekStartFor(date, firstDayOfWeek))
            .toInt()
            .coerceIn(0, weekPageCount - 1)

    val pagerState = rememberPagerState(
        initialPage = dateToWeekPage(selectedDate),
        pageCount = { weekPageCount },
    )
    val latestSelectedDate by rememberUpdatedState(selectedDate)

    LaunchedEffect(selectedDate, firstDayOfWeek) {
        val target = dateToWeekPage(selectedDate)
        if (pagerState.currentPage != target && pagerState.targetPage != target) {
            if (abs(pagerState.currentPage - target) == 1) {
                pagerState.animateScrollToPage(target)
            } else {
                pagerState.scrollToPage(target)
            }
        }
    }

    LaunchedEffect(pagerState, firstDayOfWeek) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val settledWeekStart = baseWeekStart.plusWeeks(page.toLong())
                val currentWeekStart = weekStartFor(latestSelectedDate, firstDayOfWeek)
                if (settledWeekStart != currentWeekStart) {
                    val dayOffset = ChronoUnit.DAYS.between(currentWeekStart, latestSelectedDate).coerceIn(0L, 6L)
                    onSelectDate(settledWeekStart.plusDays(dayOffset))
                }
            }
    }

    val hourHeight = 52.dp

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        val weekStart = remember(page, baseWeekStart) { baseWeekStart.plusWeeks(page.toLong()) }
        val weekDays = remember(weekStart) { (0..6).map { weekStart.plusDays(it.toLong()) } }
        val byDate = remember(weekStart, occurrencesRevision) {
            getOccurrencesInRange(weekStart, weekStart.plusDays(6)).groupBy { it.occurrenceDate }
        }
        val scrollState = rememberScrollState()

        Column(modifier = Modifier.fillMaxSize()) {
            // Week nav & day headers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GraphiumCircularIconButton(
                    icon = Icons.Rounded.ChevronLeft,
                    contentDescription = "Previous week",
                    onClick = {
                        if (page > 0) onSelectDate(selectedDate.minusWeeks(1))
                    },
                    size = 32.dp,
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                ) {
                    weekDays.forEach { day ->
                        val isToday = day == today
                        val isSel = day == selectedDate
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectDate(day) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isSel -> MaterialTheme.colorScheme.primary
                                            isToday -> MaterialTheme.colorScheme.primaryContainer
                                            else -> Color.Transparent
                                        }
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = day.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isSel -> MaterialTheme.colorScheme.onPrimary
                                        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
                GraphiumCircularIconButton(
                    icon = Icons.Rounded.ChevronRight,
                    contentDescription = "Next week",
                    onClick = {
                        if (page < weekPageCount - 1) onSelectDate(selectedDate.plusWeeks(1))
                    },
                    size = 32.dp,
                )
            }

            // 7-column hourly grid
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(bottom = 128.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(hourHeight * 24)
                        .padding(end = 8.dp),
                ) {
                    // Time gutter
                    Column(modifier = Modifier.width(38.dp)) {
                        for (h in 0 until 24) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(hourHeight),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%02d", h),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // 7 day columns
                    weekDays.forEach { day ->
                        val dayEvents = byDate[day].orEmpty().filter { !it.event.isAllDay }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                for (h in 0 until 24) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(hourHeight)
                                            .clickable { onCreateAtHour(day, h) },
                                    ) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                        )
                                    }
                                }
                            }

                            dayEvents.forEach { occ ->
                                val sz = occ.startZoned().toLocalTime()
                                val ez = occ.endZoned().toLocalTime()
                                val startMin = sz.hour * 60 + sz.minute
                                val endMin = (ez.hour * 60 + ez.minute).coerceAtLeast(startMin + 45)
                                val topDp = hourHeight * (startMin / 60f)
                                val heightDp = (hourHeight * ((endMin - startMin) / 60f)).coerceAtLeast(24.dp)
                                val accent = Color(occ.displayColor)
                                val title = if (occ.event.isPrivate && hidePrivateDetails) "Private" else occ.event.title

                                Surface(
                                    onClick = { onEventClick(occ) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = accent.copy(alpha = 0.25f),
                                    border = BorderStroke(1.dp, accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 1.5.dp)
                                        .offset(y = topDp)
                                        .height(heightDp),
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 5. YEAR VIEW (12 Mini-Month Expressive Cards)
// ============================================================================

@Composable
fun YearViewContent(
    year: Int,
    firstDayOfWeek: DayOfWeek,
    occurrencesRevision: Any,
    getOccurrencesInRange: (LocalDate, LocalDate) -> List<EventOccurrence>,
    onChangeYear: (Int) -> Unit,
    onSelectMonth: (YearMonth) -> Unit,
    onOpenDatePicker: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val pagerState = rememberPagerState(
        initialPage = yearToPage(year),
        pageCount = { YEAR_PAGE_COUNT },
    )
    val latestYear by rememberUpdatedState(year)

    LaunchedEffect(year) {
        val target = yearToPage(year)
        if (pagerState.currentPage != target && pagerState.targetPage != target) {
            if (abs(pagerState.currentPage - target) == 1) {
                pagerState.animateScrollToPage(target)
            } else {
                pagerState.scrollToPage(target)
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val settledYear = pageToYear(page)
                if (settledYear != latestYear) {
                    onChangeYear(settledYear)
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        val pageYear = remember(page) { pageToYear(page) }
        val months = remember(pageYear) { (1..12).map { YearMonth.of(pageYear, it) } }
        val rows = remember(months) { months.chunked(2) }
        val pageEventDates = remember(pageYear, occurrencesRevision) {
            val start = LocalDate.of(pageYear, 1, 1)
            val end = LocalDate.of(pageYear, 12, 31)
            getOccurrencesInRange(start, end).map { it.occurrenceDate }.toSet()
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 128.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "year_switcher_$pageYear") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GraphiumCircularIconButton(
                            icon = Icons.Rounded.ChevronLeft,
                            contentDescription = "Previous year",
                            onClick = {
                                if (page > 0) onChangeYear(pageYear - 1)
                            },
                            size = 34.dp,
                        )
                        Surface(
                            onClick = onOpenDatePicker,
                            shape = RoundedCornerShape(50),
                            color = Color.Transparent,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = pageYear.toString(),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Go to date",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        GraphiumCircularIconButton(
                            icon = Icons.Rounded.ChevronRight,
                            contentDescription = "Next year",
                            onClick = {
                                if (page < YEAR_PAGE_COUNT - 1) onChangeYear(pageYear + 1)
                            },
                            size = 34.dp,
                        )
                    }
                }
            }

            items(rows, key = { "${it.first().year}_${it.first().monthValue}" }) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { ym ->
                        MiniMonthCard(
                            yearMonth = ym,
                            today = today,
                            firstDayOfWeek = firstDayOfWeek,
                            eventDates = pageEventDates,
                            onClick = { onSelectMonth(ym) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMonthCard(
    yearMonth: YearMonth,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    eventDates: Set<LocalDate>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstDay = yearMonth.atDay(1)
    val shift = (firstDay.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val totalDays = yearMonth.lengthOfMonth()
    val cells = remember(yearMonth, firstDayOfWeek) {
        List(shift) { null } + (1..totalDays).map { yearMonth.atDay(it) }
    }
    val weeks = remember(cells) { cells.chunked(7) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = yearMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (yearMonth == YearMonth.from(today)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            weeks.forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (i in 0 until 7) {
                        val date = week.getOrNull(i)
                        val isToday = date == today
                        val hasEvent = date != null && date in eventDates
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (date != null) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isToday -> MaterialTheme.colorScheme.primary
                                                hasEvent -> MaterialTheme.colorScheme.primaryContainer
                                                else -> Color.Transparent
                                            }
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = date.dayOfMonth.toString(),
                                        fontSize = 9.sp,
                                        fontWeight = if (isToday || hasEvent) FontWeight.Bold else FontWeight.Normal,
                                        color = when {
                                            isToday -> MaterialTheme.colorScheme.onPrimary
                                            hasEvent -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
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
}

// ============================================================================
// 6. PRODUCTIVITY TAB (Tasks & Habits)
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductivityContent(
    tasks: List<TaskItem>,
    habits: List<HabitItem>,
    onSaveTask: (TaskItem) -> Unit,
    onToggleTask: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onSaveHabit: (HabitItem) -> Unit,
    onToggleHabitDay: (Long, LocalDate) -> Unit,
    onDeleteHabit: (Long) -> Unit,
) {
    val today = remember { LocalDate.now() }
    var showingHabits by remember { mutableStateOf(false) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showAddHabitDialog by remember { mutableStateOf(false) }

    val openTasksCount = remember(tasks) { tasks.count { !it.isCompleted } }
    val habitsDoneToday = remember(habits) { habits.count { it.isCompletedOn(today) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "prod_summary") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "$openTasksCount open tasks • $habitsDoneToday/${habits.size} habits done today",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GraphiumFilterPill(
                                label = "Tasks (${tasks.size})",
                                selected = !showingHabits,
                                onClick = { showingHabits = false },
                            )
                            GraphiumFilterPill(
                                label = "Habits (${habits.size})",
                                selected = showingHabits,
                                onClick = { showingHabits = true },
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                if (showingHabits) showAddHabitDialog = true else showAddTaskDialog = true
                            },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (showingHabits) "Habit" else "Task")
                        }
                    }
                }
            }
        }

        if (!showingHabits) {
            if (tasks.isEmpty()) {
                item(key = "empty_tasks") {
                    GraphiumEmptyStateCard(
                        icon = Icons.Rounded.TaskAlt,
                        title = "All caught up",
                        subtitle = "Tap + Task to add a reminder or to-do item linked to your schedule.",
                    )
                }
            } else {
                itemsIndexed(tasks, key = { _, t -> "task_${t.id}" }) { idx, task ->
                    val dueStr = task.dueDateMillis?.let {
                        "Due " + Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(taskDueFmt)
                    } ?: "No due date"
                    val meta = buildString {
                        append(dueStr)
                        append(" • ${task.priority.label}")
                        if (task.notes.isNotBlank()) append(" • ${task.notes}")
                    }
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Surface(
                            onClick = { onToggleTask(task.id) },
                            shape = com.graphium.calendar.ui.compose.components.segmentedItemShape(idx, tasks.size),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = if (task.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Toggle done",
                                    tint = if (task.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { onDeleteTask(task.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete task",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (habits.isEmpty()) {
                item(key = "empty_habits") {
                    GraphiumEmptyStateCard(
                        icon = Icons.Rounded.LocalFireDepartment,
                        title = "Build a routine",
                        subtitle = "Track daily or weekly habits and keep your streaks alive.",
                    )
                }
            } else {
                items(habits, key = { "habit_${it.id}" }) { habit ->
                    val accent = Color(habit.colorInt)
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = habit.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "Goal: ${habit.completionsThisWeek(today)}/${habit.targetDaysPerWeek} days this week • ${habit.reminderTime}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = accent.copy(alpha = 0.18f),
                                ) {
                                    Text(
                                        text = "${habit.currentStreak(today)}d streak",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                IconButton(onClick = { onDeleteHabit(habit.id) }, modifier = Modifier.size(32.dp)) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete habit",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            // Last 7 days interactive pills
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                for (offset in 6 downTo 0) {
                                    val day = today.minusDays(offset.toLong())
                                    val done = habit.isCompletedOn(day)
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(if (done) accent else MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .clickable { onToggleHabitDay(habit.id, day) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (done) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Done",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        } else {
                                            Text(
                                                text = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Task Dialog
    if (showAddTaskDialog) {
        var title by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var priority by remember { mutableStateOf(EventPriority.HIGH) }
        AlertDialog(
            onDismissRequest = { showAddTaskDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("New Task", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Task title") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        shape = RoundedCornerShape(14.dp),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EventPriority.entries.forEach { p ->
                            GraphiumFilterPill(
                                label = p.label,
                                selected = priority == p,
                                onClick = { priority = p },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = title.trim()
                        if (trimmed.isNotEmpty()) {
                            onSaveTask(
                                TaskItem(
                                    title = trimmed,
                                    notes = notes.trim(),
                                    dueDateMillis = System.currentTimeMillis() + 3_600_000L * 4,
                                    priority = priority,
                                    followUpMinutes = 60,
                                )
                            )
                            showAddTaskDialog = false
                        }
                    },
                    shape = RoundedCornerShape(50),
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTaskDialog = false }) { Text("Cancel") }
            },
        )
    }

    // Add Habit Dialog
    if (showAddHabitDialog) {
        var title by remember { mutableStateOf("") }
        var goalDays by remember { mutableIntStateOf(5) }
        val palette = remember {
            listOf(0xFF0EA5E9.toInt(), 0xFF10B981.toInt(), 0xFFF97316.toInt(), 0xFF8B5CF6.toInt(), 0xFFEC4899.toInt())
        }
        var colorIdx by remember { mutableIntStateOf(habits.size % palette.size) }

        AlertDialog(
            onDismissRequest = { showAddHabitDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("New Habit Routine", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Habit name (e.g. Evening Walk)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                    Text("Target days per week", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..7).forEach { d ->
                            GraphiumFilterPill(
                                label = "${d}d",
                                selected = goalDays == d,
                                onClick = { goalDays = d },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        palette.forEachIndexed { idx, colorInt ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(colorInt))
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
                        val trimmed = title.trim()
                        if (trimmed.isNotEmpty()) {
                            onSaveHabit(
                                HabitItem(
                                    title = trimmed,
                                    targetDaysPerWeek = goalDays,
                                    colorInt = palette[colorIdx],
                                )
                            )
                            showAddHabitDialog = false
                        }
                    },
                    shape = RoundedCornerShape(50),
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddHabitDialog = false }) { Text("Cancel") }
            },
        )
    }
}
