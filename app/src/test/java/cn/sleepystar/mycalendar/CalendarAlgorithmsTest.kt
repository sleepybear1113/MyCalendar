package cn.sleepystar.mycalendar

import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.util.buildMonthGrid
import cn.sleepystar.mycalendar.util.buildWeekBandLayout
import cn.sleepystar.mycalendar.util.expandEventsForRange
import cn.sleepystar.mycalendar.util.mapInstancesByDate
import cn.sleepystar.mycalendar.util.placeOverlappingEvents
import cn.sleepystar.mycalendar.util.weekDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class CalendarAlgorithmsTest {
    @Test
    fun buildMonthGrid_containsSixWeeksAndSevenDaysEach() {
        val grid = buildMonthGrid(LocalDate.of(2026, 5, 1), WeekStartDay.MONDAY)
        assertEquals(6, grid.size)
        assertTrue(grid.all { it.size == 7 })
    }

    @Test
    fun weekDays_respectsSundayStart() {
        val days = weekDays(LocalDate.of(2026, 5, 13), WeekStartDay.SUNDAY)
        assertEquals(LocalDate.of(2026, 5, 10), days.first())
        assertEquals(LocalDate.of(2026, 5, 16), days.last())
    }

    @Test
    fun expandEventsForRange_skipsExcludedRepeatOccurrence() {
        val event = CalendarEvent(
            id = 1,
            title = "每周例会",
            description = "",
            location = null,
            start = LocalDateTime.of(2026, 5, 4, 9, 0),
            end = LocalDateTime.of(2026, 5, 4, 10, 0),
            allDay = false,
            colorArgb = 0xFF6750A4.toInt(),
            kind = EventKind.NORMAL,
            repeatRule = EventRepeatRule.WEEKLY,
            sourceType = EventSourceType.LOCAL,
            readOnly = false,
            systemEventId = null,
            reminderMinute = 15,
            excludedDates = setOf(LocalDate.of(2026, 5, 11)),
            createdAtEpochMillis = 0,
            updatedAtEpochMillis = 0,
        )
        val instances = expandEventsForRange(listOf(event), LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31))
        assertTrue(instances.any { it.occurrenceDate == LocalDate.of(2026, 5, 4) })
        assertTrue(instances.none { it.occurrenceDate == LocalDate.of(2026, 5, 11) })
    }

    @Test
    fun placeOverlappingEvents_assignsDifferentLanes() {
        val first = CalendarEvent(
            id = 1,
            title = "A",
            description = "",
            location = null,
            start = LocalDateTime.of(2026, 5, 11, 9, 0),
            end = LocalDateTime.of(2026, 5, 11, 10, 0),
            allDay = false,
            colorArgb = 0xFF6750A4.toInt(),
            kind = EventKind.NORMAL,
            repeatRule = EventRepeatRule.NONE,
            sourceType = EventSourceType.LOCAL,
            readOnly = false,
            systemEventId = null,
            reminderMinute = 15,
            excludedDates = emptySet(),
            createdAtEpochMillis = 0,
            updatedAtEpochMillis = 0,
        )
        val second = first.copy(id = 2, title = "B", start = first.start.plusMinutes(30), end = first.end.plusMinutes(30))
        val instances = expandEventsForRange(listOf(first, second), LocalDate.of(2026, 5, 11), LocalDate.of(2026, 5, 11))
        val lanes = placeOverlappingEvents(instances)
        assertEquals(2, lanes.size)
        assertTrue(lanes.map { it.laneIndex }.toSet().size >= 2)
    }

    @Test
    fun mapInstancesByDate_includesEveryCoveredDateForCrossDayEvents() {
        val crossDay = CalendarEvent(
            id = 9,
            title = "跨天值守",
            description = "",
            location = null,
            start = LocalDateTime.of(2026, 5, 4, 20, 0),
            end = LocalDateTime.of(2026, 5, 5, 9, 0),
            allDay = false,
            colorArgb = 0xFFF59E0B.toInt(),
            kind = EventKind.NORMAL,
            repeatRule = EventRepeatRule.NONE,
            sourceType = EventSourceType.LOCAL,
            readOnly = false,
            systemEventId = null,
            reminderMinute = null,
            excludedDates = emptySet(),
            createdAtEpochMillis = 0,
            updatedAtEpochMillis = 0,
        )
        val instances = expandEventsForRange(listOf(crossDay), LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31))
        val byDate = mapInstancesByDate(instances, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31))

        assertEquals(1, byDate[LocalDate.of(2026, 5, 4)]?.size)
        assertEquals(1, byDate[LocalDate.of(2026, 5, 5)]?.size)
        assertTrue(byDate[LocalDate.of(2026, 5, 4)]?.first()?.id == crossDay.id)
        assertTrue(byDate[LocalDate.of(2026, 5, 5)]?.first()?.id == crossDay.id)
    }

    @Test
    fun eventEndingAtNextMidnight_doesNotCreateCrossDayCalendarBand() {
        val midnightEvent = CalendarEvent(
            id = 10,
            title = "当天截止",
            description = "",
            location = null,
            start = LocalDateTime.of(2026, 5, 4, 9, 0),
            end = LocalDateTime.of(2026, 5, 5, 0, 0),
            allDay = false,
            colorArgb = 0xFF6750A4.toInt(),
            kind = EventKind.NORMAL,
            repeatRule = EventRepeatRule.NONE,
            sourceType = EventSourceType.LOCAL,
            readOnly = false,
            systemEventId = null,
            reminderMinute = null,
            excludedDates = emptySet(),
            createdAtEpochMillis = 0,
            updatedAtEpochMillis = 0,
        )
        val week = weekDays(LocalDate.of(2026, 5, 4), WeekStartDay.MONDAY)
        val instances = expandEventsForRange(listOf(midnightEvent), week.first(), week.last())
        val byDate = mapInstancesByDate(instances, week.first(), week.last())
        val layout = buildWeekBandLayout(week, instances, maxVisibleLanes = 3)

        assertEquals(listOf(LocalDate.of(2026, 5, 4)), byDate.keys.toList())
        assertEquals(0, layout.visibleSegments.single().startIndex)
        assertEquals(0, layout.visibleSegments.single().endIndex)
    }

    @Test
    fun buildWeekBandLayout_createsContinuousSegmentAndOverflowCounts() {
        val longEvent = CalendarEvent(
            id = 20,
            title = "长事件",
            description = "",
            location = null,
            start = LocalDateTime.of(2026, 5, 4, 9, 0),
            end = LocalDateTime.of(2026, 5, 6, 18, 0),
            allDay = false,
            colorArgb = 0xFF6750A4.toInt(),
            kind = EventKind.NORMAL,
            repeatRule = EventRepeatRule.NONE,
            sourceType = EventSourceType.LOCAL,
            readOnly = false,
            systemEventId = null,
            reminderMinute = null,
            excludedDates = emptySet(),
            createdAtEpochMillis = 0,
            updatedAtEpochMillis = 0,
        )
        val shortEvent = longEvent.copy(
            id = 21,
            title = "短事件",
            start = LocalDateTime.of(2026, 5, 5, 10, 0),
            end = LocalDateTime.of(2026, 5, 5, 11, 0),
        )
        val another = longEvent.copy(
            id = 22,
            title = "另一条",
            start = LocalDateTime.of(2026, 5, 5, 13, 0),
            end = LocalDateTime.of(2026, 5, 5, 14, 0),
        )
        val week = weekDays(LocalDate.of(2026, 5, 5), WeekStartDay.MONDAY)
        val instances = expandEventsForRange(listOf(longEvent, shortEvent, another), week.first(), week.last())
        val layout = buildWeekBandLayout(weekDates = week, instances = instances, maxVisibleLanes = 1)

        assertEquals(1, layout.visibleSegments.size)
        assertEquals(0, layout.visibleSegments.first().startIndex)
        assertEquals(2, layout.visibleSegments.first().endIndex)
        assertEquals(2, layout.overflowCountByDate[LocalDate.of(2026, 5, 5)])

        // Dense calendars still retain every covered date when the widget has no room for bars.
        val dense = expandEventsForRange(List(1000) { longEvent.copy(id = it.toLong()) }, week.first(), week.last())
        val compact = buildWeekBandLayout(week, dense, maxVisibleLanes = 0)
        assertTrue(compact.visibleSegments.isEmpty())
        assertEquals((0..2).associate { week[it] to 1000 }, compact.overflowCountByDate)
        val expanded = buildWeekBandLayout(week, dense, maxVisibleLanes = 3)
        assertEquals(3, expanded.visibleSegments.size)
        assertEquals((0..2).associate { week[it] to 997 }, expanded.overflowCountByDate)
    }
}


