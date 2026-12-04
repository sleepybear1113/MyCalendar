package cn.sleepystar.mycalendar

import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.util.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EventOccurrenceCacheTest {
    private val date = LocalDate.of(2026, 1, 1)
    private val event = CalendarEvent(1, "跨天重复", "", null, date.atTime(23, 0), date.plusDays(2).atStartOfDay(),
        false, 0, EventKind.NORMAL, EventRepeatRule.DAILY, EventSourceType.LOCAL, false, null, null,
        excludedDates = setOf(date.plusDays(2)), createdAtEpochMillis = 0, updatedAtEpochMillis = 0)

    @Test fun unchangedSourceReusesExpansionButEditsInvalidateIt() {
        val cache = EventOccurrenceCache()
        val instances = cache.get(listOf(event), date, date.plusDays(41))
        assertSame(instances, cache.get(listOf(event.copy()), date, date.plusDays(41)))
        val changed = cache.get(listOf(event.copy(title = "修改")), date, date.plusDays(41))
        assertNotSame(instances, changed)
        assertEquals("修改", changed.first().title)
        assertTrue(cache.get(emptyList(), date, date.plusDays(41)).isEmpty())
    }

    @Test fun dayAndWeekFilteringMatchesExpansionIncludingCrossMidnightAndExceptions() {
        val cache = EventOccurrenceCache()
        val month = cache.get(listOf(event), date, date.plusDays(41))
        for (day in 0L..30L) {
            val start = date.plusDays(day)
            assertEquals(expandEventsForRange(listOf(event), start, start), month.inDateRange(start, start))
            assertEquals(expandEventsForRange(listOf(event), start, start.plusDays(6)), month.inDateRange(start, start.plusDays(6)))
        }
    }
}
