package cn.sleepystar.mycalendar.util

import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Stable page identities preserve composed neighbors when the selected date changes. */
internal class CalendarPageAxis(private val mode: HomeViewMode, private val weekStart: WeekStartDay) {
    private val first = LocalDate.of(1, 1, 1)
    private val last = LocalDate.of(9999, 12, 31)
    private val firstWeek = first.minusDays(weekOffset(first, weekStart).toLong())
    val pageCount: Int = when (mode) {
        HomeViewMode.MONTH -> 9999 * 12
        HomeViewMode.WEEK -> (ChronoUnit.DAYS.between(firstWeek, last) / 7 + 1).toInt()
        HomeViewMode.DAY -> (ChronoUnit.DAYS.between(first, last) + 1).toInt()
    }

    fun index(date: LocalDate): Int = when (mode) {
        HomeViewMode.MONTH -> (date.year - 1) * 12 + date.monthValue - 1
        HomeViewMode.WEEK -> (ChronoUnit.DAYS.between(firstWeek, date) / 7).toInt()
        HomeViewMode.DAY -> ChronoUnit.DAYS.between(first, date).toInt()
    }.coerceIn(0, pageCount - 1)

    fun date(page: Int, selection: LocalDate): LocalDate = when (mode) {
        HomeViewMode.MONTH -> YearMonth.of(page / 12 + 1, page % 12 + 1).let {
            it.atDay(selection.dayOfMonth.coerceAtMost(it.lengthOfMonth()))
        }
        HomeViewMode.WEEK -> firstWeek.plusWeeks(page.toLong()).plusDays(weekOffset(selection, weekStart).toLong())
        HomeViewMode.DAY -> first.plusDays(page.toLong())
    }.coerceIn(first, last)
}
