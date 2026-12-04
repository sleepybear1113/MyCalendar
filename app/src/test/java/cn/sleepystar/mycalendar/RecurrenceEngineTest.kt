package cn.sleepystar.mycalendar

import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.util.*
import com.nlf.calendar.Solar
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal fun testEvent(start: String = "2026-01-31T09:00", repeat: EventRepeatRule = EventRepeatRule.NONE): CalendarEvent {
    val time = LocalDateTime.parse(start)
    return CalendarEvent(1, "测试", "", null, time, time.plusHours(1), false, 0, EventKind.NORMAL,
        repeat, EventSourceType.LOCAL, false, null, 15, excludedDates = emptySet(), createdAtEpochMillis = 0, updatedAtEpochMillis = 0)
}

class RecurrenceEngineTest {
    private fun dates(event: CalendarEvent, from: String, to: String) = occurrenceDates(event, LocalDate.parse(from), LocalDate.parse(to)).map { it.toString() }

    @Test fun monthly31SkipsShortMonthsAndDoesNotDrift() {
        assertEquals(listOf("2026-01-31", "2026-03-31", "2026-05-31"), dates(testEvent(repeat = EventRepeatRule.MONTHLY), "2026-01-01", "2026-05-31"))
    }
    @Test fun monthlyExplicitDayDoesNotInventAnOccurrenceOnAnchor() {
        val event = testEvent("2026-01-02T09:00", EventRepeatRule.MONTHLY).copy(repeatDay = 15)
        assertEquals(listOf("2026-01-15", "2026-02-15"), dates(event, "2026-01-01", "2026-02-28"))
    }
    @Test fun fromEndCountsInEachMonth() {
        assertEquals(listOf("2026-01-30", "2026-02-27", "2026-03-30"), dates(testEvent("2026-01-01T09:00", EventRepeatRule.MONTHLY_FROM_END).copy(repeatDay = 2), "2026-01-01", "2026-03-31"))
    }
    @Test fun leapBirthdayKeepsFebruary29() {
        assertEquals(listOf("2024-02-29", "2028-02-29", "2032-02-29"), dates(testEvent("2024-02-29T09:00", EventRepeatRule.YEARLY), "2024-01-01", "2032-12-31"))
    }
    @Test fun lunarRecurrenceIncludesLeapMonth() {
        val event = testEvent("2023-01-22T09:00", EventRepeatRule.LUNAR_MONTHLY).copy(reminderMinute = 0)
        val result = occurrenceDates(event, LocalDate.parse("2023-01-22"), LocalDate.parse("2024-02-09"))
        assertEquals(13, result.size)
        assertTrue(result.any { Solar.fromYmd(it.year, it.monthValue, it.dayOfMonth).lunar.month < 0 })
        assertTrue(result.all { Solar.fromYmd(it.year, it.monthValue, it.dayOfMonth).lunar.day == 1 })
    }
    @Test fun lunar30SkipsSmallMonths() {
        val result = occurrenceDates(testEvent("2023-01-22T09:00", EventRepeatRule.LUNAR_MONTHLY_DAY).copy(repeatDay = 30), LocalDate.parse("2023-01-22"), LocalDate.parse("2024-02-09"))
        assertTrue(result.size in 5..8)
        assertTrue(result.all { Solar.fromYmd(it.year, it.monthValue, it.dayOfMonth).lunar.day == 30 })
    }
    @Test fun lunarLastDayFollowsActualMonthLength() {
        val result = occurrenceDates(testEvent("2023-01-22T09:00", EventRepeatRule.LUNAR_MONTHLY_FROM_END).copy(repeatDay = 1), LocalDate.parse("2023-01-22"), LocalDate.parse("2024-02-09"))
        assertEquals(13, result.size)
        assertTrue(result.all { val next = it.plusDays(1); Solar.fromYmd(next.year, next.monthValue, next.dayOfMonth).lunar.day == 1 })
    }
    @Test fun allDayRepeatRetainsExclusiveMultiDayDuration() {
        val event = testEvent("2026-01-01T00:00", EventRepeatRule.MONTHLY).copy(allDay = true, end = LocalDateTime.parse("2026-01-04T00:00"))
        val result = expandEventsForRange(listOf(event), LocalDate.parse("2026-02-02"), LocalDate.parse("2026-02-04"))
        assertEquals(LocalDateTime.parse("2026-02-04T00:00"), result.single().end)
        assertEquals(listOf("2026-02-02", "2026-02-03"), mapInstancesByDate(result, LocalDate.parse("2026-02-02"), LocalDate.parse("2026-02-04")).keys.map { it.toString() })
    }
    @Test fun nextReminderSkipsDeletedOccurrenceAndUsesAllDayClock() {
        val event = testEvent("2026-01-01T00:00", EventRepeatRule.DAILY).copy(allDay = true,
            end = LocalDateTime.parse("2026-01-02T00:00"), reminderMinute = 0, allDayReminderTime = LocalTime.of(9, 0), excludedDates = setOf(LocalDate.parse("2026-10-23")))
        assertEquals(LocalDateTime.parse("2026-10-24T09:00"), nextReminder(event, LocalDateTime.parse("2026-10-23T08:00"))?.trigger)
    }
    @Test fun cutoffAppliesToNextAlarm() {
        val event = testEvent("2026-01-01T09:00", EventRepeatRule.DAILY).copy(repeatUntil = LocalDate.parse("2026-01-02"))
        assertNull(nextReminder(event, LocalDateTime.parse("2026-01-02T10:00")))
    }
    @Test fun overlapGroupsUseIndependentColumnCounts() {
        val a = testEvent("2026-01-01T09:00")
        val b = a.copy(id = 2, start = a.start.plusMinutes(30), end = a.end.plusMinutes(30))
        val c = a.copy(id = 3, start = a.start.plusHours(3), end = a.end.plusHours(3))
        val result = placeOverlappingEvents(expandEventsForRange(listOf(a,b,c), a.start.toLocalDate(), a.start.toLocalDate()))
        assertEquals(listOf(2,2,1), result.map { it.laneCount })
        assertEquals(0, result.last().laneIndex)
    }
    @Test fun continuationFlagsDistinguishWeekBreaks() {
        val event = testEvent("2026-01-01T09:00").copy(end = LocalDateTime.parse("2026-01-14T10:00"))
        val week = weekDays(LocalDate.parse("2026-01-06"), WeekStartDay.MONDAY)
        val band = buildWeekBandLayout(week, expandEventsForRange(listOf(event), week.first(), week.last()), 3).visibleSegments.single()
        assertTrue(band.continuesBefore)
        assertTrue(band.continuesAfter)
    }
    @Test fun adjustedWorkingSaturdayOverridesWeekendColor() {
        val date = LocalDate.parse("2026-05-09")
        assertEquals(DayKind.WEEKEND, dayKind(date, null))
        assertEquals(DayKind.ADJUSTED_WORKDAY, dayKind(date, HolidayInfo(date, "", holidayType = HolidayType.WORKDAY)))
        assertEquals(DayKind.HOLIDAY, dayKind(date, HolidayInfo(date, "", holidayType = HolidayType.HOLIDAY)))
    }
}
