package cn.sleepystar.mycalendar.util

import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import java.time.LocalDate

/** Screen-scoped, bounded cache. Date selection, colors and holiday loading don't change recurrence. */
internal class EventOccurrenceCache {
    private var source: List<CalendarEvent>? = null
    private val ranges = object : LinkedHashMap<Pair<LocalDate, LocalDate>, List<CalendarEventInstance>>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<LocalDate, LocalDate>, List<CalendarEventInstance>>?): Boolean = size > 4
    }

    @Synchronized
    fun get(events: List<CalendarEvent>, start: LocalDate, end: LocalDate): List<CalendarEventInstance> {
        if (source != events) {
            source = events.toList()
            ranges.clear()
        }
        return ranges.getOrPut(start to end) { expandEventsForRange(events, start, end) }
    }
}

internal fun List<CalendarEventInstance>.inDateRange(start: LocalDate, end: LocalDate): List<CalendarEventInstance> =
    filter { it.start.toLocalDate() <= end && displayEndDate(it.start, it.end, it.allDay) >= start }
