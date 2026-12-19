package com.graphium.calendar.ui.compose

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graphium.calendar.model.CalendarViewMode
import com.graphium.calendar.ui.CalendarViewModel
import com.graphium.calendar.ui.compose.components.CalendarRootTab
import com.graphium.calendar.ui.compose.components.GraphiumBrandPill
import com.graphium.calendar.ui.compose.components.GraphiumCalendarFloatingNavBar
import com.graphium.calendar.ui.compose.components.GraphiumCircularIconButton
import com.graphium.calendar.ui.compose.components.GraphiumExpressiveSwitch
import com.graphium.calendar.ui.compose.components.GraphiumFilterPill
import com.graphium.calendar.ui.compose.components.GraphiumSectionHeader
import com.graphium.calendar.ui.compose.components.GraphiumSegmentedRow
import com.graphium.calendar.ui.compose.components.GraphiumTone
import com.graphium.calendar.ui.compose.components.GraphiumTopGradientBackdrop
import com.graphium.calendar.ui.compose.theme.graphiumPageTitleStyle
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val headerMonthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

@Composable
fun CalendarMainApp(
    viewModel: CalendarViewModel,
    activeRootTab: CalendarRootTab,
    onSelectRootTab: (CalendarRootTab) -> Unit,
    hidePrivateDetails: Boolean,
    firstDayOfWeek: DayOfWeek,
    detailEventId: Long?,
    onOpenDetailEvent: (Long) -> Unit,
    onDismissDetailEvent: () -> Unit,
    onCreateEvent: (LocalDate, Int) -> Unit,
    onEditEvent: (Long) -> Unit,
    onDeleteEvent: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onJoinMeeting: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val saveableHolder = rememberSaveableStateHolder()

    val calendars by viewModel.calendars.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val visibleMonth by viewModel.visibleMonth.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()

    var showSearchSheet by remember { mutableStateOf(false) }
    var showGoToDateSheet by remember { mutableStateOf(false) }

    val today = remember { LocalDate.now() }
    val occurrencesRevision = remember(events, calendars) { Pair(events, calendars) }

    val agendaOccurrences = remember(selectedDate, occurrencesRevision) {
        viewModel.getOccurrencesInRange(selectedDate, selectedDate.plusDays(60))
    }
    val selectedDayTasks = remember(selectedDate, tasks) {
        viewModel.getTasksForDate(selectedDate)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .width(304.dp)
                        .verticalScroll(rememberScrollState())
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GraphiumBrandPill(label = "Graphium Calendar")
                        Text(
                            text = "Views & Calendars",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    GraphiumSectionHeader(title = "CALENDAR VIEWS", modifier = Modifier.padding(horizontal = 4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        CalendarViewMode.entries.forEachIndexed { idx, mode ->
                            val isSel = activeRootTab == CalendarRootTab.CALENDAR && viewMode == mode
                            GraphiumSegmentedRow(
                                title = mode.label,
                                selected = isSel,
                                trailingContent = if (isSel) {
                                    { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                index = idx,
                                count = CalendarViewMode.entries.size,
                                onClick = {
                                    viewModel.setViewMode(mode)
                                    onSelectRootTab(CalendarRootTab.CALENDAR)
                                    scope.launch { drawerState.close() }
                                },
                            )
                        }
                    }

                    GraphiumSectionHeader(title = "CALENDARS", modifier = Modifier.padding(horizontal = 4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        calendars.forEachIndexed { idx, cal ->
                            GraphiumSegmentedRow(
                                title = cal.name,
                                subtitle = if (cal.isPrivate) "Private" else cal.accountType.label,
                                leadingContent = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(cal.colorInt)),
                                    )
                                },
                                trailingContent = {
                                    GraphiumExpressiveSwitch(
                                        checked = cal.isVisible,
                                        onCheckedChange = { checked ->
                                            viewModel.toggleCalendarVisibility(cal.id, checked)
                                        },
                                    )
                                },
                                index = idx,
                                count = calendars.size,
                                onClick = { viewModel.toggleCalendarVisibility(cal.id, !cal.isVisible) },
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        GraphiumSegmentedRow(
                            title = "Go to Date",
                            subtitle = "Jump to any year, month, or day",
                            icon = Icons.Rounded.CalendarMonth,
                            tone = GraphiumTone.SECONDARY,
                            showChevron = true,
                            index = 0,
                            count = 2,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showGoToDateSheet = true
                            },
                        )
                        GraphiumSegmentedRow(
                            title = "Settings & .ics Backup",
                            subtitle = "Theme, calendars, notifications",
                            icon = Icons.Rounded.Settings,
                            tone = GraphiumTone.PRIMARY,
                            showChevron = true,
                            index = 1,
                            count = 2,
                            onClick = {
                                scope.launch { drawerState.close() }
                                onOpenSettings()
                            },
                        )
                    }
                }
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            GraphiumTopGradientBackdrop()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                // Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            GraphiumCircularIconButton(
                                icon = Icons.Rounded.Menu,
                                contentDescription = "Open drawer",
                                onClick = { scope.launch { drawerState.open() } },
                            )
                            GraphiumBrandPill(label = "Graphium")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Today pill badge
                            Surface(
                                onClick = {
                                    viewModel.jumpToToday()
                                    onSelectRootTab(CalendarRootTab.CALENDAR)
                                },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ) {
                                Text(
                                    text = "Today ${today.dayOfMonth}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                )
                            }
                            GraphiumCircularIconButton(
                                icon = Icons.Rounded.Search,
                                contentDescription = "Search events",
                                onClick = { showSearchSheet = true },
                            )
                            GraphiumCircularIconButton(
                                icon = Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                onClick = onOpenSettings,
                            )
                        }
                    }

                    if (activeRootTab == CalendarRootTab.TASKS) {
                        Text(
                            text = "Tasks & Habits",
                            style = graphiumPageTitleStyle(),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    } else {
                        Surface(
                            onClick = { showGoToDateSheet = true },
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Transparent,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(end = 6.dp),
                            ) {
                                Text(
                                    text = if (viewMode == CalendarViewMode.YEAR) {
                                        visibleMonth.year.toString()
                                    } else {
                                        visibleMonth.format(headerMonthFormatter)
                                    },
                                    style = graphiumPageTitleStyle(),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Go to date",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }

                    if (activeRootTab == CalendarRootTab.CALENDAR) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(CalendarViewMode.entries) { mode ->
                                GraphiumFilterPill(
                                    label = mode.label,
                                    selected = viewMode == mode,
                                    onClick = { viewModel.setViewMode(mode) },
                                )
                            }
                        }
                    }
                }

                // Active Content Body (scroll state preserved per tab/view)
                val bodyKey = if (activeRootTab == CalendarRootTab.TASKS) "tasks" else "cal_${viewMode.name}"
                AnimatedContent(
                    targetState = bodyKey,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    label = "calendarBodyTransition",
                ) { key ->
                    saveableHolder.SaveableStateProvider(key = key) {
                        if (activeRootTab == CalendarRootTab.TASKS) {
                            ProductivityContent(
                                tasks = tasks,
                                habits = habits,
                                onSaveTask = { viewModel.saveTask(it) },
                                onToggleTask = { viewModel.toggleTaskCompleted(it) },
                                onDeleteTask = { viewModel.deleteTask(it) },
                                onSaveHabit = { viewModel.saveHabit(it) },
                                onToggleHabitDay = { id, date -> viewModel.toggleHabitDate(id, date) },
                                onDeleteHabit = { viewModel.deleteHabit(it) },
                            )
                        } else {
                            when (viewMode) {
                                CalendarViewMode.MONTH -> MonthViewContent(
                                    visibleMonth = visibleMonth,
                                    selectedDate = selectedDate,
                                    firstDayOfWeek = firstDayOfWeek,
                                    occurrencesRevision = occurrencesRevision,
                                    getOccurrencesInRange = { s, e -> viewModel.getOccurrencesInRange(s, e) },
                                    selectedDayTasks = selectedDayTasks,
                                    hidePrivateDetails = hidePrivateDetails,
                                    onChangeMonth = { viewModel.setVisibleMonth(it) },
                                    onSelectDate = { viewModel.selectDate(it) },
                                    onOpenDatePicker = { showGoToDateSheet = true },
                                    onEventClick = { onOpenDetailEvent(it.event.id) },
                                    onJoinMeeting = onJoinMeeting,
                                    onToggleTask = { viewModel.toggleTaskCompleted(it) },
                                )

                                CalendarViewMode.AGENDA -> AgendaViewContent(
                                    anchorDate = selectedDate,
                                    occurrences = agendaOccurrences,
                                    hidePrivateDetails = hidePrivateDetails,
                                    onEventClick = { onOpenDetailEvent(it.event.id) },
                                    onJoinMeeting = onJoinMeeting,
                                )

                                CalendarViewMode.DAY -> DayViewContent(
                                    selectedDate = selectedDate,
                                    occurrencesRevision = occurrencesRevision,
                                    getOccurrencesInRange = { s, e -> viewModel.getOccurrencesInRange(s, e) },
                                    hidePrivateDetails = hidePrivateDetails,
                                    onSelectDate = { viewModel.selectDate(it) },
                                    onEventClick = { onOpenDetailEvent(it.event.id) },
                                    onCreateAtHour = { date, hour -> onCreateEvent(date, hour) },
                                )

                                CalendarViewMode.WEEK -> WeekViewContent(
                                    selectedDate = selectedDate,
                                    firstDayOfWeek = firstDayOfWeek,
                                    occurrencesRevision = occurrencesRevision,
                                    getOccurrencesInRange = { s, e -> viewModel.getOccurrencesInRange(s, e) },
                                    hidePrivateDetails = hidePrivateDetails,
                                    onSelectDate = { viewModel.selectDate(it) },
                                    onEventClick = { onOpenDetailEvent(it.event.id) },
                                    onCreateAtHour = { date, hour -> onCreateEvent(date, hour) },
                                )

                                CalendarViewMode.YEAR -> YearViewContent(
                                    year = visibleMonth.year,
                                    firstDayOfWeek = firstDayOfWeek,
                                    occurrencesRevision = occurrencesRevision,
                                    getOccurrencesInRange = { s, e -> viewModel.getOccurrencesInRange(s, e) },
                                    onChangeYear = { y -> viewModel.setVisibleMonth(YearMonth.of(y, visibleMonth.monthValue)) },
                                    onSelectMonth = { ym ->
                                        viewModel.setVisibleMonth(ym)
                                        viewModel.selectDate(ym.atDay(1))
                                        viewModel.setViewMode(CalendarViewMode.MONTH)
                                    },
                                    onOpenDatePicker = { showGoToDateSheet = true },
                                )
                            }
                        }
                    }
                }
            }

            // Expressive New Event FAB (Calendar tab)
            AnimatedVisibility(
                visible = activeRootTab == CalendarRootTab.CALENDAR,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 84.dp),
            ) {
                FloatingActionButton(
                    onClick = { onCreateEvent(selectedDate, -1) },
                    shape = RoundedCornerShape(22.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create event")
                }
            }

            // Floating Pixel Pill Bottom Navigation Bar
            GraphiumCalendarFloatingNavBar(
                selectedTab = activeRootTab,
                onSelectTab = onSelectRootTab,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    // Event Detail Sheet
    detailEventId?.let { evId ->
        val ev = remember(evId, events) { viewModel.repository.getEventById(evId) }
        if (ev != null) {
            val cal = calendars.firstOrNull { it.id == ev.calendarId }
            EventDetailModalSheet(
                event = ev,
                calendar = cal,
                hidePrivateDetails = hidePrivateDetails,
                onDismiss = onDismissDetailEvent,
                onJoinMeeting = onJoinMeeting,
                onEdit = {
                    onDismissDetailEvent()
                    onEditEvent(ev.id)
                },
                onDelete = {
                    onDismissDetailEvent()
                    onDeleteEvent(ev.id)
                },
            )
        } else {
            onDismissDetailEvent()
        }
    }

    // Search Sheet
    if (showSearchSheet) {
        CalendarSearchModalSheet(
            hidePrivateDetails = hidePrivateDetails,
            onSearch = { filter -> viewModel.searchEvents(filter) },
            onSelectEvent = { occ ->
                showSearchSheet = false
                onOpenDetailEvent(occ.event.id)
            },
            onJoinMeeting = onJoinMeeting,
            onDismiss = { showSearchSheet = false },
        )
    }

    // Go to Date Sheet (jump to any year, month, or day)
    if (showGoToDateSheet) {
        val initialPickerDate = if (YearMonth.from(selectedDate) == visibleMonth) {
            selectedDate
        } else {
            visibleMonth.atDay(selectedDate.dayOfMonth.coerceAtMost(visibleMonth.lengthOfMonth()))
        }
        GoToDateModalSheet(
            initialDate = initialPickerDate,
            firstDayOfWeek = firstDayOfWeek,
            onSelectDate = { date ->
                showGoToDateSheet = false
                viewModel.selectDate(date)
                onSelectRootTab(CalendarRootTab.CALENDAR)
                if (viewMode == CalendarViewMode.YEAR) {
                    viewModel.setViewMode(CalendarViewMode.MONTH)
                }
            },
            onDismiss = { showGoToDateSheet = false },
        )
    }
}
