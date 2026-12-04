package cn.sleepystar.mycalendar

import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.util.CalendarPageAxis
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CalendarPageAxisTest {
    @Test fun roundTripsDatesAndClampsMonthEndsWithoutChangingPageIdentity() {
        for (mode in HomeViewMode.entries) for (start in WeekStartDay.entries) {
            val axis = CalendarPageAxis(mode, start)
            for (date in listOf(LocalDate.of(1, 1, 1), LocalDate.of(2024, 2, 29), LocalDate.of(2026, 12, 31), LocalDate.of(9999, 12, 31))) {
                assertEquals(date, axis.date(axis.index(date), date))
                assertTrue(axis.index(date) in 0 until axis.pageCount)
            }
        }
        val month = CalendarPageAxis(HomeViewMode.MONTH, WeekStartDay.MONDAY)
        val january = LocalDate.of(2026, 1, 31)
        assertEquals(LocalDate.of(2026, 2, 28), month.date(month.index(january) + 1, january))
        assertEquals(month.index(january), month.index(january.withDayOfMonth(1)))
    }
}
