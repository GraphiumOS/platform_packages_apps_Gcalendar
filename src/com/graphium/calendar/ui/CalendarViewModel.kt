package com.graphium.calendar.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.graphium.calendar.data.CalendarPreferences
import com.graphium.calendar.data.CalendarRepository
import com.graphium.calendar.model.CalendarAccount
import com.graphium.calendar.model.CalendarEvent
import com.graphium.calendar.model.CalendarViewMode
import com.graphium.calendar.model.EventFilter
import com.graphium.calendar.model.EventOccurrence
import com.graphium.calendar.model.HabitItem
import com.graphium.calendar.model.TaskItem
import com.graphium.calendar.system.CalendarAppWidgetProvider
import com.graphium.calendar.system.LiveEventNotificationManager
import com.graphium.calendar.system.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class CalendarViewModel(application: Application) : AndroidViewModel(application) {

    val repository: CalendarRepository = CalendarRepository.getInstance(application)
    val preferences: CalendarPreferences = CalendarPreferences(application)

    val calendars: StateFlow<List<CalendarAccount>> = repository.calendars
    val events: StateFlow<List<CalendarEvent>> = repository.events
    val tasks: StateFlow<List<TaskItem>> = repository.tasks
    val habits: StateFlow<List<HabitItem>> = repository.habits

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _visibleMonth = MutableStateFlow(YearMonth.now())
    val visibleMonth: StateFlow<YearMonth> = _visibleMonth.asStateFlow()

    private val _viewMode = MutableStateFlow(preferences.lastViewMode)
    val viewMode: StateFlow<CalendarViewMode> = _viewMode.asStateFlow()

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        _visibleMonth.value = YearMonth.from(date)
    }

    fun setVisibleMonth(month: YearMonth) {
        _visibleMonth.value = month
    }

    fun jumpToToday() {
        val today = LocalDate.now()
        _selectedDate.value = today
        _visibleMonth.value = YearMonth.from(today)
    }

    fun setViewMode(mode: CalendarViewMode) {
        _viewMode.value = mode
        preferences.lastViewMode = mode
    }

    fun getOccurrencesInRange(start: LocalDate, end: LocalDate): List<EventOccurrence> =
        repository.getOccurrencesInRange(start, end)

    fun getTasksForDate(date: LocalDate): List<TaskItem> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        return tasks.value.filter { task ->
            val dueMillis = task.dueDateMillis
            if (dueMillis == null) {
                date == today && !task.isCompleted
            } else {
                val dueDate = Instant.ofEpochMilli(dueMillis).atZone(zone).toLocalDate()
                dueDate == date || (date == today && dueDate.isBefore(today) && !task.isCompleted)
            }
        }
    }

    fun rescheduleEvent(eventId: Long, newStartMillis: Long, newEndMillis: Long) {
        if (repository.rescheduleEvent(eventId, newStartMillis, newEndMillis)) {
            repository.getEventById(eventId)?.let {
                ReminderScheduler.scheduleEventReminders(getApplication(), it)
            }
            syncSystemSurfaces()
        }
    }

    fun moveEventToDate(eventId: Long, targetDate: LocalDate) {
        if (repository.moveEventToDate(eventId, targetDate)) {
            repository.getEventById(eventId)?.let {
                ReminderScheduler.scheduleEventReminders(getApplication(), it)
            }
            syncSystemSurfaces()
        }
    }

    fun toggleCalendarVisibility(calendarId: Long, visible: Boolean) {
        repository.toggleCalendarVisibility(calendarId, visible)
        syncSystemSurfaces()
    }

    fun saveTask(task: TaskItem) {
        val id = repository.saveTask(task)
        if (!task.isCompleted && task.dueDateMillis != null) {
            ReminderScheduler.scheduleTaskFollowUp(getApplication(), task.copy(id = id))
        }
    }

    fun toggleTaskCompleted(taskId: Long) = repository.toggleTaskCompleted(taskId)
    fun deleteTask(taskId: Long) = repository.deleteTask(taskId)

    fun saveHabit(habit: HabitItem) = repository.saveHabit(habit)
    fun toggleHabitDate(habitId: Long, date: LocalDate) = repository.toggleHabitDate(habitId, date)
    fun deleteHabit(habitId: Long) = repository.deleteHabit(habitId)

    fun searchEvents(filter: EventFilter): List<EventOccurrence> = repository.searchEvents(filter)

    fun syncSystemSurfaces() {
        val app = getApplication<Application>()
        CalendarAppWidgetProvider.requestWidgetUpdate(app)
        LiveEventNotificationManager.updateLiveNotification(app)
    }
}
