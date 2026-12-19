package com.graphium.calendar.data

import com.graphium.calendar.model.CalendarEvent
import com.graphium.calendar.model.EventCategory
import com.graphium.calendar.model.RecurrenceRule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

object IcsManager {

    private val utcFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
    private val localDateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val dateOnlyFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun exportToIcs(events: List<CalendarEvent>): String {
        val sb = StringBuilder()
        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//Graphium//Next-Gen Calendar//EN")
        sb.appendLine("CALSCALE:GREGORIAN")
        sb.appendLine("METHOD:PUBLISH")

        val nowStamp = Instant.now().atOffset(ZoneOffset.UTC).format(utcFormatter)

        for (event in events) {
            sb.appendLine("BEGIN:VEVENT")
            sb.appendLine("UID:${event.uid}")
            sb.appendLine("DTSTAMP:$nowStamp")

            if (event.isAllDay) {
                val startDate = Instant.ofEpochMilli(event.startEpochMillis)
                    .atZone(ZoneId.systemDefault()).toLocalDate()
                val endDate = Instant.ofEpochMilli(event.endEpochMillis)
                    .atZone(ZoneId.systemDefault()).toLocalDate().plusDays(1)
                sb.appendLine("DTSTART;VALUE=DATE:${startDate.format(dateOnlyFormatter)}")
                sb.appendLine("DTEND;VALUE=DATE:${endDate.format(dateOnlyFormatter)}")
            } else {
                val startUtc = Instant.ofEpochMilli(event.startEpochMillis)
                    .atOffset(ZoneOffset.UTC).format(utcFormatter)
                val endUtc = Instant.ofEpochMilli(event.endEpochMillis)
                    .atOffset(ZoneOffset.UTC).format(utcFormatter)
                sb.appendLine("DTSTART:$startUtc")
                sb.appendLine("DTEND:$endUtc")
                sb.appendLine("X-WR-TIMEZONE:${event.timeZoneId}")
            }

            sb.appendLine("SUMMARY:${escapeText(event.title)}")
            if (event.description.isNotBlank()) {
                sb.appendLine("DESCRIPTION:${escapeText(event.description)}")
            }
            if (event.location.isNotBlank()) {
                sb.appendLine("LOCATION:${escapeText(event.location)}")
            }
            if (event.meetingLink.isNotBlank()) {
                sb.appendLine("URL:${event.meetingLink}")
            }
            event.recurrenceRule.rruleValue?.let { rrule ->
                sb.appendLine("RRULE:$rrule")
            }
            sb.appendLine("CATEGORIES:${event.category.name}")
            if (event.isPrivate) {
                sb.appendLine("CLASS:PRIVATE")
            }

            for (reminder in event.remindersMinutes) {
                sb.appendLine("BEGIN:VALARM")
                sb.appendLine("ACTION:DISPLAY")
                sb.appendLine("TRIGGER:-PT${reminder}M")
                sb.appendLine("DESCRIPTION:Reminder")
                sb.appendLine("END:VALARM")
            }
            sb.appendLine("END:VEVENT")
        }

        sb.appendLine("END:VCALENDAR")
        return sb.toString()
    }

    fun importFromIcs(rawIcs: String, targetCalendarId: Long): List<CalendarEvent> {
        val unfolded = rawIcs.replace("\r\n ", "").replace("\n ", "")
            .replace("\r\n\t", "").replace("\n\t", "")
        val lines = unfolded.lines()

        val imported = mutableListOf<CalendarEvent>()
        var inEvent = false
        var inAlarm = false

        var uid = ""
        var summary = ""
        var description = ""
        var location = ""
        var url = ""
        var startMillis = 0L
        var endMillis = 0L
        var isAllDay = false
        var timeZoneId = ZoneId.systemDefault().id
        var recurrence = RecurrenceRule.NONE
        var category = EventCategory.PERSONAL
        var isPrivate = false

        for (rawLine in lines) {
            val line = rawLine.trim()
            when {
                line == "BEGIN:VEVENT" -> {
                    inEvent = true
                    inAlarm = false
                    uid = UUID.randomUUID().toString()
                    summary = ""
                    description = ""
                    location = ""
                    url = ""
                    startMillis = 0L
                    endMillis = 0L
                    isAllDay = false
                    timeZoneId = ZoneId.systemDefault().id
                    recurrence = RecurrenceRule.NONE
                    category = EventCategory.PERSONAL
                    isPrivate = false
                }
                line == "BEGIN:VALARM" -> inAlarm = true
                line == "END:VALARM" -> inAlarm = false
                line == "END:VEVENT" && inEvent -> {
                    if (summary.isNotBlank() && startMillis > 0L) {
                        val effectiveEnd = if (endMillis > startMillis) endMillis else startMillis + 3_600_000L
                        imported.add(
                            CalendarEvent(
                                uid = uid,
                                calendarId = targetCalendarId,
                                title = unescapeText(summary),
                                description = unescapeText(description),
                                location = unescapeText(location),
                                meetingLink = url,
                                startEpochMillis = startMillis,
                                endEpochMillis = effectiveEnd,
                                isAllDay = isAllDay,
                                timeZoneId = timeZoneId,
                                recurrenceRule = recurrence,
                                category = category,
                                isPrivate = isPrivate
                            )
                        )
                    }
                    inEvent = false
                }
                inEvent && !inAlarm -> {
                    val colonIndex = line.indexOf(':')
                    if (colonIndex > 0) {
                        val keyPart = line.substring(0, colonIndex)
                        val valuePart = line.substring(colonIndex + 1)
                        val key = keyPart.substringBefore(';').uppercase()
                        when (key) {
                            "UID" -> uid = valuePart
                            "SUMMARY" -> summary = valuePart
                            "DESCRIPTION" -> description = valuePart
                            "LOCATION" -> location = valuePart
                            "URL" -> url = valuePart
                            "RRULE" -> recurrence = RecurrenceRule.fromRrule(valuePart)
                            "CLASS" -> isPrivate = valuePart.equals("PRIVATE", ignoreCase = true)
                            "CATEGORIES" -> {
                                category = EventCategory.entries.firstOrNull {
                                    it.name.equals(valuePart.substringBefore(','), ignoreCase = true)
                                } ?: EventCategory.PERSONAL
                            }
                            "X-WR-TIMEZONE" -> {
                                if (runCatching { ZoneId.of(valuePart) }.isSuccess) {
                                    timeZoneId = valuePart
                                }
                            }
                            "DTSTART" -> {
                                val parsed = parseIcsDateTime(keyPart, valuePart)
                                startMillis = parsed.first
                                isAllDay = parsed.second
                                parsed.third?.let { timeZoneId = it }
                            }
                            "DTEND" -> {
                                val parsed = parseIcsDateTime(keyPart, valuePart)
                                endMillis = if (parsed.second) parsed.first - 60_000L else parsed.first
                            }
                        }
                    }
                }
            }
        }
        return imported
    }

    private fun parseIcsDateTime(keyPart: String, value: String): Triple<Long, Boolean, String?> {
        val tzParam = keyPart.split(';')
            .firstOrNull { it.startsWith("TZID=", ignoreCase = true) }
            ?.substringAfter('=')
        val zone = tzParam?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

        return when {
            keyPart.contains("VALUE=DATE", ignoreCase = true) || value.length == 8 -> {
                val date = runCatching { LocalDate.parse(value.take(8), dateOnlyFormatter) }
                    .getOrDefault(LocalDate.now())
                Triple(date.atStartOfDay(zone).toInstant().toEpochMilli(), true, tzParam)
            }
            value.endsWith("Z") -> {
                val dt = runCatching { LocalDateTime.parse(value, utcFormatter) }
                    .getOrDefault(LocalDateTime.now())
                Triple(dt.toInstant(ZoneOffset.UTC).toEpochMilli(), false, null)
            }
            else -> {
                val dt = runCatching { LocalDateTime.parse(value.take(15), localDateTimeFormatter) }
                    .getOrDefault(LocalDateTime.now())
                Triple(dt.atZone(zone).toInstant().toEpochMilli(), false, tzParam)
            }
        }
    }

    private fun escapeText(text: String): String =
        text.replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace(",", "\\,")
            .replace(";", "\\;")

    private fun unescapeText(text: String): String =
        text.replace("\\n", "\n")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")
}
