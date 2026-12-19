package com.graphium.calendar.data

import com.graphium.calendar.model.EventOccurrence
import com.graphium.calendar.model.FreeSlot
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Deterministic overlap detection and open time-slot finder.
 */
object ScheduleConflictHelper {

    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    fun detectConflicts(
        occurrences: List<EventOccurrence>,
        candidateStartMillis: Long,
        candidateEndMillis: Long,
        excludeEventId: Long = -1L
    ): List<EventOccurrence> {
        return occurrences.filter { occ ->
            !occ.event.isAllDay &&
                occ.event.id != excludeEventId &&
                candidateStartMillis < occ.occurrenceEndMillis &&
                occ.occurrenceStartMillis < candidateEndMillis
        }
    }

    fun findFreeSlots(
        date: LocalDate,
        dayOccurrences: List<EventOccurrence>,
        requiredMinutes: Long = 60L,
        workStartHour: Int = 8,
        workEndHour: Int = 20,
        excludeEventId: Long = -1L
    ): List<FreeSlot> {
        val zone = ZoneId.systemDefault()
        val windowStart = date.atTime(LocalTime.of(workStartHour, 0)).atZone(zone).toInstant().toEpochMilli()
        val windowEnd = date.atTime(LocalTime.of(workEndHour, 0)).atZone(zone).toInstant().toEpochMilli()

        val busy = dayOccurrences
            .filter { !it.event.isAllDay && it.event.id != excludeEventId }
            .map { maxOf(it.occurrenceStartMillis, windowStart) to minOf(it.occurrenceEndMillis, windowEnd) }
            .filter { it.second > it.first }
            .sortedBy { it.first }

        val merged = mutableListOf<Pair<Long, Long>>()
        for (interval in busy) {
            if (merged.isEmpty() || interval.first > merged.last().second) {
                merged.add(interval)
            } else {
                val last = merged.removeAt(merged.lastIndex)
                merged.add(last.first to maxOf(last.second, interval.second))
            }
        }

        val slots = mutableListOf<FreeSlot>()
        var cursor = windowStart
        for ((busyStart, busyEnd) in merged) {
            val gapMin = (busyStart - cursor) / 60_000L
            if (gapMin >= requiredMinutes) {
                val s = Instant.ofEpochMilli(cursor).atZone(zone).toLocalTime()
                val e = Instant.ofEpochMilli(busyStart).atZone(zone).toLocalTime()
                slots.add(FreeSlot(date, s, e, gapMin, "${s.format(timeFormatter)} – ${e.format(timeFormatter)}"))
            }
            cursor = maxOf(cursor, busyEnd)
        }
        val tailMin = (windowEnd - cursor) / 60_000L
        if (tailMin >= requiredMinutes) {
            val s = Instant.ofEpochMilli(cursor).atZone(zone).toLocalTime()
            val e = Instant.ofEpochMilli(windowEnd).atZone(zone).toLocalTime()
            slots.add(FreeSlot(date, s, e, tailMin, "${s.format(timeFormatter)} – ${e.format(timeFormatter)}"))
        }
        return slots
    }
}
