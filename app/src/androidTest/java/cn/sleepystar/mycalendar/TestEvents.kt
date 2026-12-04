package cn.sleepystar.mycalendar

import cn.sleepystar.mycalendar.data.model.*
import java.time.LocalDateTime

internal fun sampleEvent(start: String = "2026-01-01T09:00", repeat: EventRepeatRule = EventRepeatRule.NONE): CalendarEvent {
    val time = LocalDateTime.parse(start)
    return CalendarEvent(0, "MyCalendar integration test", "", null, time, time.plusHours(1), false,
        0xFF6750A4.toInt(), EventKind.NORMAL, repeat, EventSourceType.LOCAL, false, null, null,
        excludedDates = emptySet(), createdAtEpochMillis = 0, updatedAtEpochMillis = 0)
}
