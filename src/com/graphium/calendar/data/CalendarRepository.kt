package com.graphium.calendar.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import com.graphium.calendar.model.AccessLevel
import com.graphium.calendar.model.AccountType
import com.graphium.calendar.model.CalendarAccount
import com.graphium.calendar.model.CalendarEvent
import com.graphium.calendar.model.EventCategory
import com.graphium.calendar.model.EventFilter
import com.graphium.calendar.model.EventOccurrence
import com.graphium.calendar.model.EventPriority
import com.graphium.calendar.model.HabitItem
import com.graphium.calendar.model.RecurrenceRule
import com.graphium.calendar.model.TaskItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

class CalendarRepository(context: Context) {

    private val dbHelper = CalendarDbHelper(context.applicationContext)

    private val _calendars = MutableStateFlow<List<CalendarAccount>>(emptyList())
    val calendars: StateFlow<List<CalendarAccount>> = _calendars.asStateFlow()

    private val _events = MutableStateFlow<List<CalendarEvent>>(emptyList())
    val events: StateFlow<List<CalendarEvent>> = _events.asStateFlow()

    private val _tasks = MutableStateFlow<List<TaskItem>>(emptyList())
    val tasks: StateFlow<List<TaskItem>> = _tasks.asStateFlow()

    private val _habits = MutableStateFlow<List<HabitItem>>(emptyList())
    val habits: StateFlow<List<HabitItem>> = _habits.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshAll() {
        _calendars.value = loadCalendars()
        _events.value = loadEvents()
        _tasks.value = loadTasks()
        _habits.value = loadHabits()
    }

    // --- Calendars ---

    private fun loadCalendars(): List<CalendarAccount> {
        val result = mutableListOf<CalendarAccount>()
        dbHelper.readableDatabase.query(
            CalendarDbHelper.TABLE_CALENDARS, null, null, null, null, null, "id ASC"
        ).use { c ->
            while (c.moveToNext()) {
                result.add(c.toCalendarAccount())
            }
        }
        return result
    }

    fun saveCalendar(account: CalendarAccount): Long {
        val values = ContentValues().apply {
            put("name", account.name)
            put("color_int", account.colorInt)
            put("is_visible", if (account.isVisible) 1 else 0)
            put("is_private", if (account.isPrivate) 1 else 0)
            put("account_type", account.accountType.name)
            put("is_encrypted", if (account.isEncrypted) 1 else 0)
            put("access_level", account.accessLevel.name)
            put("sync_url", account.syncUrl)
        }
        val db = dbHelper.writableDatabase
        val id = if (account.id == 0L) {
            db.insert(CalendarDbHelper.TABLE_CALENDARS, null, values)
        } else {
            db.update(CalendarDbHelper.TABLE_CALENDARS, values, "id = ?", arrayOf(account.id.toString()))
            account.id
        }
        _calendars.value = loadCalendars()
        return id
    }

    fun toggleCalendarVisibility(calendarId: Long, visible: Boolean) {
        val values = ContentValues().apply { put("is_visible", if (visible) 1 else 0) }
        dbHelper.writableDatabase.update(
            CalendarDbHelper.TABLE_CALENDARS, values, "id = ?", arrayOf(calendarId.toString())
        )
        _calendars.value = loadCalendars()
    }

    fun deleteCalendar(calendarId: Long) {
        if (_calendars.value.size <= 1) return
        val db = dbHelper.writableDatabase
        db.delete(CalendarDbHelper.TABLE_EVENTS, "calendar_id = ?", arrayOf(calendarId.toString()))
        db.delete(CalendarDbHelper.TABLE_CALENDARS, "id = ?", arrayOf(calendarId.toString()))
        refreshAll()
    }

    // --- Events ---

    private fun loadEvents(): List<CalendarEvent> {
        val result = mutableListOf<CalendarEvent>()
        dbHelper.readableDatabase.query(
            CalendarDbHelper.TABLE_EVENTS, null, null, null, null, null, "start_millis ASC"
        ).use { c ->
            while (c.moveToNext()) {
                result.add(c.toCalendarEvent())
            }
        }
        return result
    }

    fun getEventById(eventId: Long): CalendarEvent? = _events.value.firstOrNull { it.id == eventId }

    fun saveEvent(event: CalendarEvent): Long {
        val values = ContentValues().apply {
            put("uid", event.uid)
            put("calendar_id", event.calendarId)
            put("title", event.title)
            put("description", event.description)
            put("location", event.location)
            put("meeting_link", event.meetingLink)
            put("start_millis", event.startEpochMillis)
            put("end_millis", event.endEpochMillis)
            put("is_all_day", if (event.isAllDay) 1 else 0)
            put("time_zone_id", event.timeZoneId)
            put("recurrence_rule", event.recurrenceRule.name)
            put("recurrence_count", event.recurrenceCount)
            put("recurrence_until", event.recurrenceUntilMillis)
            put("category", event.category.name)
            put("priority", event.priority.name)
            put("is_private", if (event.isPrivate) 1 else 0)
            put("reminders_json", JSONArray(event.remindersMinutes).toString())
            put("location_reminder", event.locationReminder)
            put("persistent_alert", if (event.persistentAlert) 1 else 0)
            put("reminder_sound_uri", event.reminderSoundUri)
            put("prep_minutes", event.prepMinutes)
            put("travel_minutes", event.travelMinutes)
            put("notes", event.notes)
            put("attachments_json", JSONArray(event.attachments).toString())
            put("attendees_json", JSONArray(event.attendees).toString())
            if (event.colorOverride != null) put("color_override", event.colorOverride) else putNull("color_override")
            put("is_completed", if (event.isCompleted) 1 else 0)
        }
        val db = dbHelper.writableDatabase
        val id = if (event.id == 0L) {
            db.insert(CalendarDbHelper.TABLE_EVENTS, null, values)
        } else {
            db.update(CalendarDbHelper.TABLE_EVENTS, values, "id = ?", arrayOf(event.id.toString()))
            event.id
        }
        _events.value = loadEvents()
        return id
    }

    fun deleteEvent(eventId: Long) {
        dbHelper.writableDatabase.delete(
            CalendarDbHelper.TABLE_EVENTS, "id = ?", arrayOf(eventId.toString())
        )
        _events.value = loadEvents()
    }

    fun rescheduleEvent(eventId: Long, newStartMillis: Long, newEndMillis: Long): Boolean {
        val existing = getEventById(eventId) ?: return false
        saveEvent(existing.copy(startEpochMillis = newStartMillis, endEpochMillis = newEndMillis))
        return true
    }

    fun moveEventToDate(eventId: Long, targetDate: LocalDate): Boolean {
        val existing = getEventById(eventId) ?: return false
        val zone = ZoneId.systemDefault()
        val oldStart = existing.startZoned(zone)
        val durationMillis = (existing.endEpochMillis - existing.startEpochMillis).coerceAtLeast(900_000L)
        val newStart = targetDate.atTime(oldStart.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
        val newEnd = newStart + durationMillis
        return rescheduleEvent(eventId, newStart, newEnd)
    }

    fun markEventCompleted(eventId: Long, completed: Boolean) {
        val existing = getEventById(eventId) ?: return
        saveEvent(existing.copy(isCompleted = completed))
    }

    fun importEvents(imported: List<CalendarEvent>): Int {
        var count = 0
        for (ev in imported) {
            saveEvent(ev.copy(id = 0L))
            count++
        }
        return count
    }

    // --- Occurrence expansion (recurrence + multi-day + conflict tagging) ---

    fun getOccurrencesInRange(
        startDate: LocalDate,
        endDate: LocalDate,
        includeHiddenCalendars: Boolean = false
    ): List<EventOccurrence> {
        val zone = ZoneId.systemDefault()
        val calMap = _calendars.value.associateBy { it.id }
        val raw = mutableListOf<EventOccurrence>()

        for (event in _events.value) {
            val cal = calMap[event.calendarId]
            if (!includeHiddenCalendars && cal != null && !cal.isVisible) continue

            val calColor = cal?.colorInt ?: event.category.defaultColor
            val calName = cal?.name ?: "Calendar"

            val eventStartZoned = event.startZoned(zone)
            val eventEndZoned = event.endZoned(zone)
            val durationMillis = (event.endEpochMillis - event.startEpochMillis).coerceAtLeast(900_000L)
            val spanDays = ChronoUnit.DAYS.between(eventStartZoned.toLocalDate(), eventEndZoned.toLocalDate())
                .coerceAtLeast(0L)

            val occurrenceStartDates = expandRecurrenceDates(
                baseStartDate = eventStartZoned.toLocalDate(),
                rule = event.recurrenceRule,
                rangeStart = startDate.minusDays(spanDays),
                rangeEnd = endDate,
                maxCount = event.recurrenceCount,
                untilMillis = event.recurrenceUntilMillis,
                zone = zone
            )

            for (occStartDate in occurrenceStartDates) {
                val occStartMillis = occStartDate
                    .atTime(eventStartZoned.toLocalTime())
                    .atZone(zone).toInstant().toEpochMilli()
                val occEndMillis = occStartMillis + durationMillis

                for (dayOffset in 0L..spanDays) {
                    val day = occStartDate.plusDays(dayOffset)
                    if (day.isBefore(startDate) || day.isAfter(endDate)) continue
                    raw.add(
                        EventOccurrence(
                            event = event,
                            calendarColor = calColor,
                            calendarName = calName,
                            occurrenceStartMillis = occStartMillis,
                            occurrenceEndMillis = occEndMillis,
                            occurrenceDate = day,
                            isMultiDayContinuation = dayOffset > 0L
                        )
                    )
                }
            }
        }

        // Tag overlapping timed events on the same day
        val byDate = raw.groupBy { it.occurrenceDate }
        val tagged = mutableListOf<EventOccurrence>()
        for ((_, dayList) in byDate) {
            val sorted = dayList.sortedWith(
                compareBy<EventOccurrence> { !it.event.isAllDay }
                    .thenBy { it.occurrenceStartMillis }
            )
            for (i in sorted.indices) {
                val item = sorted[i]
                var conflict = false
                if (!item.event.isAllDay) {
                    for (j in sorted.indices) {
                        if (i == j) continue
                        val other = sorted[j]
                        if (other.event.isAllDay) continue
                        if (item.occurrenceStartMillis < other.occurrenceEndMillis &&
                            other.occurrenceStartMillis < item.occurrenceEndMillis
                        ) {
                            conflict = true
                            break
                        }
                    }
                }
                tagged.add(item.copy(hasConflict = conflict))
            }
        }

        return tagged.sortedWith(
            compareBy<EventOccurrence> { it.occurrenceDate }
                .thenBy { !it.event.isAllDay }
                .thenBy { it.occurrenceStartMillis }
        )
    }

    fun getNextUpcomingOccurrence(nowMillis: Long = System.currentTimeMillis()): EventOccurrence? {
        val today = LocalDate.now()
        val occurrences = getOccurrencesInRange(today, today.plusDays(14))
        return occurrences.firstOrNull { !it.event.isAllDay && it.occurrenceEndMillis > nowMillis }
            ?: occurrences.firstOrNull { it.occurrenceDate >= today }
    }

    fun searchEvents(filter: EventFilter): List<EventOccurrence> {
        val today = LocalDate.now()
        val base = getOccurrencesInRange(today.minusMonths(3), today.plusMonths(6), includeHiddenCalendars = true)
        val q = filter.query.trim().lowercase()
        val seenEventIds = mutableSetOf<Long>()
        return base.filter { occ ->
            val ev = occ.event
            if (!filter.includePrivate && ev.isPrivate) return@filter false
            if (filter.calendarIds.isNotEmpty() && ev.calendarId !in filter.calendarIds) return@filter false
            if (filter.categories.isNotEmpty() && ev.category !in filter.categories) return@filter false
            if (filter.minPriority != null && ev.priority.ordinal < filter.minPriority.ordinal) return@filter false
            if (filter.onlyWithMeetingLink && ev.meetingLink.isBlank()) return@filter false
            val matchesQuery = q.isEmpty() ||
                ev.title.lowercase().contains(q) ||
                ev.description.lowercase().contains(q) ||
                ev.location.lowercase().contains(q) ||
                ev.notes.lowercase().contains(q) ||
                ev.attendees.any { it.lowercase().contains(q) } ||
                occ.calendarName.lowercase().contains(q)
            matchesQuery && seenEventIds.add(ev.id)
        }
    }

    private fun expandRecurrenceDates(
        baseStartDate: LocalDate,
        rule: RecurrenceRule,
        rangeStart: LocalDate,
        rangeEnd: LocalDate,
        maxCount: Int,
        untilMillis: Long,
        zone: ZoneId
    ): List<LocalDate> {
        if (rule == RecurrenceRule.NONE) {
            return if (!baseStartDate.isBefore(rangeStart) && !baseStartDate.isAfter(rangeEnd)) {
                listOf(baseStartDate)
            } else emptyList()
        }

        val untilDate = if (untilMillis > 0L) {
            Instant.ofEpochMilli(untilMillis).atZone(zone).toLocalDate()
        } else null

        val effectiveEnd = if (untilDate != null && untilDate.isBefore(rangeEnd)) untilDate else rangeEnd
        if (baseStartDate.isAfter(effectiveEnd)) return emptyList()

        val dates = mutableListOf<LocalDate>()
        var cursor = baseStartDate
        var emittedTotal = 0
        var guard = 0

        while (!cursor.isAfter(effectiveEnd) && guard < 1500) {
            guard++
            val matchesPattern = when (rule) {
                RecurrenceRule.WEEKDAYS -> cursor.dayOfWeek != DayOfWeek.SATURDAY && cursor.dayOfWeek != DayOfWeek.SUNDAY
                else -> true
            }

            if (matchesPattern) {
                emittedTotal++
                if (maxCount > 0 && emittedTotal > maxCount) break
                if (!cursor.isBefore(rangeStart)) {
                    dates.add(cursor)
                }
            }

            cursor = when (rule) {
                RecurrenceRule.DAILY, RecurrenceRule.WEEKDAYS -> cursor.plusDays(1)
                RecurrenceRule.WEEKLY -> cursor.plusWeeks(1)
                RecurrenceRule.BIWEEKLY -> cursor.plusWeeks(2)
                RecurrenceRule.MONTHLY -> cursor.plusMonths(1)
                RecurrenceRule.YEARLY -> cursor.plusYears(1)
                RecurrenceRule.NONE -> break
            }
        }
        return dates
    }

    // --- Tasks ---

    private fun loadTasks(): List<TaskItem> {
        val result = mutableListOf<TaskItem>()
        dbHelper.readableDatabase.query(
            CalendarDbHelper.TABLE_TASKS, null, null, null, null, null,
            "is_completed ASC, due_date_millis ASC"
        ).use { c ->
            while (c.moveToNext()) {
                result.add(c.toTaskItem())
            }
        }
        return result
    }

    fun saveTask(task: TaskItem): Long {
        val values = ContentValues().apply {
            put("title", task.title)
            put("notes", task.notes)
            if (task.dueDateMillis != null) put("due_date_millis", task.dueDateMillis) else putNull("due_date_millis")
            put("priority", task.priority.name)
            put("is_completed", if (task.isCompleted) 1 else 0)
            put("follow_up_minutes", task.followUpMinutes)
            put("calendar_id", task.calendarId)
        }
        val db = dbHelper.writableDatabase
        val id = if (task.id == 0L) {
            db.insert(CalendarDbHelper.TABLE_TASKS, null, values)
        } else {
            db.update(CalendarDbHelper.TABLE_TASKS, values, "id = ?", arrayOf(task.id.toString()))
            task.id
        }
        _tasks.value = loadTasks()
        return id
    }

    fun toggleTaskCompleted(taskId: Long) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        saveTask(task.copy(isCompleted = !task.isCompleted))
    }

    fun deleteTask(taskId: Long) {
        dbHelper.writableDatabase.delete(CalendarDbHelper.TABLE_TASKS, "id = ?", arrayOf(taskId.toString()))
        _tasks.value = loadTasks()
    }

    // --- Habits ---

    private fun loadHabits(): List<HabitItem> {
        val result = mutableListOf<HabitItem>()
        dbHelper.readableDatabase.query(
            CalendarDbHelper.TABLE_HABITS, null, null, null, null, null, "id ASC"
        ).use { c ->
            while (c.moveToNext()) {
                result.add(c.toHabitItem())
            }
        }
        return result
    }

    fun saveHabit(habit: HabitItem): Long {
        val values = ContentValues().apply {
            put("title", habit.title)
            put("target_days_per_week", habit.targetDaysPerWeek)
            put("color_int", habit.colorInt)
            put("completed_dates_json", JSONArray(habit.completedDates.toList()).toString())
            put("reminder_time", habit.reminderTime)
        }
        val db = dbHelper.writableDatabase
        val id = if (habit.id == 0L) {
            db.insert(CalendarDbHelper.TABLE_HABITS, null, values)
        } else {
            db.update(CalendarDbHelper.TABLE_HABITS, values, "id = ?", arrayOf(habit.id.toString()))
            habit.id
        }
        _habits.value = loadHabits()
        return id
    }

    fun toggleHabitDate(habitId: Long, date: LocalDate) {
        val habit = _habits.value.firstOrNull { it.id == habitId } ?: return
        val key = date.toString()
        val updated = habit.completedDates.toMutableSet()
        if (!updated.add(key)) updated.remove(key)
        saveHabit(habit.copy(completedDates = updated))
    }

    fun deleteHabit(habitId: Long) {
        dbHelper.writableDatabase.delete(CalendarDbHelper.TABLE_HABITS, "id = ?", arrayOf(habitId.toString()))
        _habits.value = loadHabits()
    }

    // --- Cursors ---

    private fun Cursor.toCalendarAccount(): CalendarAccount = CalendarAccount(
        id = getLong(getColumnIndexOrThrow("id")),
        name = getString(getColumnIndexOrThrow("name")),
        colorInt = getInt(getColumnIndexOrThrow("color_int")),
        isVisible = getInt(getColumnIndexOrThrow("is_visible")) == 1,
        isPrivate = getInt(getColumnIndexOrThrow("is_private")) == 1,
        accountType = runCatching {
            AccountType.valueOf(getString(getColumnIndexOrThrow("account_type")))
        }.getOrDefault(AccountType.LOCAL),
        isEncrypted = getInt(getColumnIndexOrThrow("is_encrypted")) == 1,
        accessLevel = runCatching {
            AccessLevel.valueOf(getString(getColumnIndexOrThrow("access_level")))
        }.getOrDefault(AccessLevel.OWNER),
        syncUrl = getString(getColumnIndexOrThrow("sync_url")) ?: ""
    )

    private fun Cursor.toCalendarEvent(): CalendarEvent {
        val colorIdx = getColumnIndexOrThrow("color_override")
        return CalendarEvent(
            id = getLong(getColumnIndexOrThrow("id")),
            uid = getString(getColumnIndexOrThrow("uid")),
            calendarId = getLong(getColumnIndexOrThrow("calendar_id")),
            title = getString(getColumnIndexOrThrow("title")),
            description = getString(getColumnIndexOrThrow("description")) ?: "",
            location = getString(getColumnIndexOrThrow("location")) ?: "",
            meetingLink = getString(getColumnIndexOrThrow("meeting_link")) ?: "",
            startEpochMillis = getLong(getColumnIndexOrThrow("start_millis")),
            endEpochMillis = getLong(getColumnIndexOrThrow("end_millis")),
            isAllDay = getInt(getColumnIndexOrThrow("is_all_day")) == 1,
            timeZoneId = getString(getColumnIndexOrThrow("time_zone_id")) ?: ZoneId.systemDefault().id,
            recurrenceRule = runCatching {
                RecurrenceRule.valueOf(getString(getColumnIndexOrThrow("recurrence_rule")))
            }.getOrDefault(RecurrenceRule.NONE),
            recurrenceCount = getInt(getColumnIndexOrThrow("recurrence_count")),
            recurrenceUntilMillis = getLong(getColumnIndexOrThrow("recurrence_until")),
            category = runCatching {
                EventCategory.valueOf(getString(getColumnIndexOrThrow("category")))
            }.getOrDefault(EventCategory.PERSONAL),
            priority = runCatching {
                EventPriority.valueOf(getString(getColumnIndexOrThrow("priority")))
            }.getOrDefault(EventPriority.NORMAL),
            isPrivate = getInt(getColumnIndexOrThrow("is_private")) == 1,
            remindersMinutes = parseIntList(getString(getColumnIndexOrThrow("reminders_json"))),
            locationReminder = getString(getColumnIndexOrThrow("location_reminder")) ?: "",
            persistentAlert = getInt(getColumnIndexOrThrow("persistent_alert")) == 1,
            reminderSoundUri = getString(getColumnIndexOrThrow("reminder_sound_uri")) ?: "",
            prepMinutes = getInt(getColumnIndexOrThrow("prep_minutes")),
            travelMinutes = getInt(getColumnIndexOrThrow("travel_minutes")),
            notes = getString(getColumnIndexOrThrow("notes")) ?: "",
            attachments = parseStringList(getString(getColumnIndexOrThrow("attachments_json"))),
            attendees = parseStringList(getString(getColumnIndexOrThrow("attendees_json"))),
            colorOverride = if (isNull(colorIdx)) null else getInt(colorIdx),
            isCompleted = getInt(getColumnIndexOrThrow("is_completed")) == 1
        )
    }

    private fun Cursor.toTaskItem(): TaskItem {
        val dueIdx = getColumnIndexOrThrow("due_date_millis")
        return TaskItem(
            id = getLong(getColumnIndexOrThrow("id")),
            title = getString(getColumnIndexOrThrow("title")),
            notes = getString(getColumnIndexOrThrow("notes")) ?: "",
            dueDateMillis = if (isNull(dueIdx)) null else getLong(dueIdx),
            priority = runCatching {
                EventPriority.valueOf(getString(getColumnIndexOrThrow("priority")))
            }.getOrDefault(EventPriority.NORMAL),
            isCompleted = getInt(getColumnIndexOrThrow("is_completed")) == 1,
            followUpMinutes = getInt(getColumnIndexOrThrow("follow_up_minutes")),
            calendarId = getLong(getColumnIndexOrThrow("calendar_id"))
        )
    }

    private fun Cursor.toHabitItem(): HabitItem = HabitItem(
        id = getLong(getColumnIndexOrThrow("id")),
        title = getString(getColumnIndexOrThrow("title")),
        targetDaysPerWeek = getInt(getColumnIndexOrThrow("target_days_per_week")),
        colorInt = getInt(getColumnIndexOrThrow("color_int")),
        completedDates = parseStringList(getString(getColumnIndexOrThrow("completed_dates_json"))).toSet(),
        reminderTime = getString(getColumnIndexOrThrow("reminder_time")) ?: "08:00"
    )

    private fun parseIntList(json: String?): List<Int> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { arr.getInt(it) }
        }.getOrDefault(emptyList())
    }

    private fun parseStringList(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    companion object {
        @Volatile
        private var INSTANCE: CalendarRepository? = null

        fun getInstance(context: Context): CalendarRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CalendarRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
