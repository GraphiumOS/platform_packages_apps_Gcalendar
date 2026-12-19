package com.graphium.calendar.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

enum class CalendarViewMode(val label: String) {
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year"),
    AGENDA("Agenda")
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED Black")
}

enum class AccountType(val label: String) {
    LOCAL("Local"),
    PUBLIC("Public Holidays"),
    SHARED("Shared")
}

enum class AccessLevel(val label: String) {
    OWNER("Owner"),
    EDITOR("Editor"),
    VIEW_ONLY("View Only")
}

enum class RecurrenceRule(val label: String, val rruleValue: String?) {
    NONE("Does not repeat", null),
    DAILY("Every day", "FREQ=DAILY"),
    WEEKLY("Every week", "FREQ=WEEKLY"),
    BIWEEKLY("Every 2 weeks", "FREQ=WEEKLY;INTERVAL=2"),
    WEEKDAYS("Weekdays (Mon–Fri)", "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"),
    MONTHLY("Every month", "FREQ=MONTHLY"),
    YEARLY("Every year", "FREQ=YEARLY");

    companion object {
        fun fromRrule(raw: String?): RecurrenceRule {
            if (raw.isNullOrBlank()) return NONE
            val upper = raw.uppercase()
            return when {
                upper.contains("BYDAY=MO,TU,WE,TH,FR") -> WEEKDAYS
                upper.contains("FREQ=WEEKLY") && upper.contains("INTERVAL=2") -> BIWEEKLY
                upper.contains("FREQ=DAILY") -> DAILY
                upper.contains("FREQ=WEEKLY") -> WEEKLY
                upper.contains("FREQ=MONTHLY") -> MONTHLY
                upper.contains("FREQ=YEARLY") -> YEARLY
                else -> NONE
            }
        }
    }
}

enum class EventCategory(val label: String, val defaultColor: Int) {
    WORK("Work", 0xFF1A73E8.toInt()),
    MEETING("Meeting", 0xFF7B1FA2.toInt()),
    PERSONAL("Personal", 0xFF0F9D58.toInt()),
    HOLIDAY("Holiday & Festival", 0xFFD84315.toInt()),
    HEALTH("Health", 0xFFE65100.toInt()),
    TRAVEL("Travel", 0xFF00838F.toInt()),
    FOCUS("Focus", 0xFF3949AB.toInt()),
    SOCIAL("Social", 0xFFD81B60.toInt()),
    REMINDER("Reminder", 0xFFF9AB00.toInt())
}

enum class EventPriority(val label: String) {
    LOW("Low"),
    NORMAL("Normal"),
    HIGH("High"),
    CRITICAL("Critical")
}

data class CalendarAccount(
    val id: Long = 0L,
    val name: String,
    val colorInt: Int,
    val isVisible: Boolean = true,
    val isPrivate: Boolean = false,
    val accountType: AccountType = AccountType.LOCAL,
    val isEncrypted: Boolean = true,
    val accessLevel: AccessLevel = AccessLevel.OWNER,
    val syncUrl: String = ""
)

data class CalendarEvent(
    val id: Long = 0L,
    val uid: String = UUID.randomUUID().toString(),
    val calendarId: Long = 1L,
    val title: String,
    val description: String = "",
    val location: String = "",
    val meetingLink: String = "",
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val isAllDay: Boolean = false,
    val timeZoneId: String = ZoneId.systemDefault().id,
    val recurrenceRule: RecurrenceRule = RecurrenceRule.NONE,
    val recurrenceCount: Int = 0,
    val recurrenceUntilMillis: Long = 0L,
    val category: EventCategory = EventCategory.PERSONAL,
    val priority: EventPriority = EventPriority.NORMAL,
    val isPrivate: Boolean = false,
    val remindersMinutes: List<Int> = listOf(15),
    val locationReminder: String = "",
    val persistentAlert: Boolean = false,
    val reminderSoundUri: String = "",
    val prepMinutes: Int = 0,
    val travelMinutes: Int = 0,
    val notes: String = "",
    val attachments: List<String> = emptyList(),
    val attendees: List<String> = emptyList(),
    val colorOverride: Int? = null,
    val isCompleted: Boolean = false
) {
    fun startZoned(zone: ZoneId = ZoneId.systemDefault()): ZonedDateTime =
        Instant.ofEpochMilli(startEpochMillis).atZone(zone)

    fun endZoned(zone: ZoneId = ZoneId.systemDefault()): ZonedDateTime =
        Instant.ofEpochMilli(endEpochMillis).atZone(zone)

    fun eventTimeZone(): ZoneId = runCatching { ZoneId.of(timeZoneId) }.getOrDefault(ZoneId.systemDefault())
}

data class EventOccurrence(
    val event: CalendarEvent,
    val calendarColor: Int,
    val calendarName: String,
    val occurrenceStartMillis: Long,
    val occurrenceEndMillis: Long,
    val occurrenceDate: LocalDate,
    val isMultiDayContinuation: Boolean = false,
    val hasConflict: Boolean = false
) {
    val displayColor: Int get() = event.colorOverride ?: calendarColor

    fun startZoned(zone: ZoneId = ZoneId.systemDefault()): ZonedDateTime =
        Instant.ofEpochMilli(occurrenceStartMillis).atZone(zone)

    fun endZoned(zone: ZoneId = ZoneId.systemDefault()): ZonedDateTime =
        Instant.ofEpochMilli(occurrenceEndMillis).atZone(zone)
}

data class FreeSlot(
    val date: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val durationMinutes: Long,
    val label: String
)

data class TaskItem(
    val id: Long = 0L,
    val title: String,
    val notes: String = "",
    val dueDateMillis: Long? = null,
    val priority: EventPriority = EventPriority.NORMAL,
    val isCompleted: Boolean = false,
    val followUpMinutes: Int = 60,
    val calendarId: Long = 1L
)

data class HabitItem(
    val id: Long = 0L,
    val title: String,
    val targetDaysPerWeek: Int = 5,
    val colorInt: Int = 0xFF0F9D58.toInt(),
    val completedDates: Set<String> = emptySet(),
    val reminderTime: String = "08:00"
) {
    fun isCompletedOn(date: LocalDate): Boolean = completedDates.contains(date.toString())

    fun currentStreak(today: LocalDate = LocalDate.now()): Int {
        var streak = 0
        var cursor = if (isCompletedOn(today)) today else today.minusDays(1)
        while (completedDates.contains(cursor.toString())) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun completionsThisWeek(today: LocalDate = LocalDate.now()): Int {
        val startOfWeek = today.minusDays((today.dayOfWeek.value - 1).toLong())
        var count = 0
        for (i in 0..6) {
            if (completedDates.contains(startOfWeek.plusDays(i.toLong()).toString())) count++
        }
        return count
    }
}

data class EventFilter(
    val query: String = "",
    val calendarIds: Set<Long> = emptySet(),
    val categories: Set<EventCategory> = emptySet(),
    val minPriority: EventPriority? = null,
    val onlyWithMeetingLink: Boolean = false,
    val includePrivate: Boolean = true
)
