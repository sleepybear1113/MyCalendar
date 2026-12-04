package cn.sleepystar.mycalendar.util

import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import com.nlf.calendar.LunarMonth
import com.nlf.calendar.Solar
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.YearMonth
import kotlinx.coroutines.flow.map

/** All ranges passed to this engine are inclusive dates. Event end timestamps are exclusive. */
fun expandEventsForRange(events: List<CalendarEvent>, start: LocalDate, end: LocalDate): List<CalendarEventInstance> {
    if (end < start) return emptyList()
    return events.flatMap { event ->
        val span = ChronoUnit.DAYS.between(event.start.toLocalDate(), displayEndDate(event.start, event.end, event.allDay)).coerceAtLeast(0)
        occurrenceDates(event, start.minusDays(span), end).map { date ->
            val occurrenceStart = occurrenceStart(event, date)
            CalendarEventInstance(event, date, occurrenceStart, occurrenceEnd(event, occurrenceStart))
        }.filter { it.start.toLocalDate() <= end && displayEndDate(it.start, it.end, it.allDay) >= start }
    }.sortedWith(compareBy<CalendarEventInstance> { it.start }.thenBy { it.end }.thenBy { it.id })
}

/** Anchor every month/year to the original date; absent dates are skipped, never clamped. */
fun occurrenceDates(event: CalendarEvent, from: LocalDate, through: LocalDate): List<LocalDate> {
    val anchor = event.start.toLocalDate()
    val start = maxOf(anchor, from)
    val end = minOf(through, event.repeatUntil ?: through)
    if (end < start) return emptyList()
    val dates = mutableListOf<LocalDate>()
    when (event.repeatRule) {
        EventRepeatRule.NONE -> if (anchor in start..end) dates += anchor
        EventRepeatRule.DAILY, EventRepeatRule.WEEKLY -> {
            val step = if (event.repeatRule == EventRepeatRule.DAILY) 1L else 7L
            val offset = ChronoUnit.DAYS.between(anchor, start)
            var date = anchor.plusDays(((offset + step - 1) / step) * step)
            while (date <= end) { dates += date; date = date.plusDays(step) }
        }
        EventRepeatRule.MONTHLY, EventRepeatRule.MONTHLY_FROM_END -> {
            var month = YearMonth.from(start)
            while (month <= YearMonth.from(end)) {
                val requested = event.repeatDay ?: anchor.dayOfMonth
                val day = if (event.repeatRule == EventRepeatRule.MONTHLY_FROM_END) month.lengthOfMonth() - requested + 1 else requested
                if (day in 1..month.lengthOfMonth()) dates += month.atDay(day)
                month = month.plusMonths(1)
            }
        }
        EventRepeatRule.YEARLY -> for (year in start.year..end.year) {
            val month = YearMonth.of(year, anchor.month)
            if (anchor.dayOfMonth <= month.lengthOfMonth()) dates += month.atDay(anchor.dayOfMonth)
        }
        EventRepeatRule.LUNAR_MONTHLY, EventRepeatRule.LUNAR_MONTHLY_DAY, EventRepeatRule.LUNAR_MONTHLY_FROM_END -> {
            val firstLunar = start.toSolar().lunar
            val anchorDay = anchor.toSolar().lunar.day
            var month = LunarMonth.fromYm(firstLunar.year, firstLunar.month)
            while (true) {
                val first = Solar.fromJulianDay(month.firstJulianDay).toLocalDate()
                if (first > end) break
                val requested = if (event.repeatRule == EventRepeatRule.LUNAR_MONTHLY) anchorDay else event.repeatDay ?: anchorDay
                val day = if (event.repeatRule == EventRepeatRule.LUNAR_MONTHLY_FROM_END) month.dayCount - requested + 1 else requested
                if (day in 1..month.dayCount) dates += first.plusDays(day - 1L)
                month = month.next(1) // Includes leap months (represented by a negative month number).
            }
        }
    }
    return dates.filter { it in start..end && it !in event.excludedDates }
}

fun occurrenceStart(event: CalendarEvent, date: LocalDate): LocalDateTime =
    if (event.allDay) date.atStartOfDay() else date.atTime(event.start.toLocalTime())

fun occurrenceEnd(event: CalendarEvent, start: LocalDateTime): LocalDateTime = if (event.allDay) {
    start.plusDays(ChronoUnit.DAYS.between(event.start.toLocalDate(), event.end.toLocalDate()).coerceAtLeast(1))
} else start.plus(Duration.between(event.start, event.end))

@Suppress("UNUSED_PARAMETER")
fun displayEndDate(start: LocalDateTime, end: LocalDateTime, allDay: Boolean): LocalDate =
    if (end.toLocalTime() == LocalTime.MIDNIGHT && end.toLocalDate() > start.toLocalDate()) end.toLocalDate().minusDays(1) else end.toLocalDate()

fun reminderTrigger(event: CalendarEvent, occurrence: LocalDate): LocalDateTime =
    (if (event.allDay) occurrence.atTime(event.allDayReminderTime) else occurrenceStart(event, occurrence))
        .minusMinutes((event.reminderMinute ?: 0).toLong())

data class UpcomingReminder(val occurrenceDate: LocalDate, val trigger: LocalDateTime)

fun nextReminder(event: CalendarEvent, after: LocalDateTime): UpcomingReminder? {
    if (!event.remindInApp || event.reminderMinute == null) return null
    val from = after.plusMinutes(event.reminderMinute.toLong()).toLocalDate().minusDays(1)
    val through = maxOf(from, event.start.toLocalDate(), event.excludedDates.maxOrNull() ?: from).plusYears(8)
    return occurrenceDates(event, from, through).asSequence()
        .map { UpcomingReminder(it, reminderTrigger(event, it)) }
        .firstOrNull { it.trigger > after }
}

fun EventRepeatRule.isLunar(): Boolean = this in setOf(EventRepeatRule.LUNAR_MONTHLY, EventRepeatRule.LUNAR_MONTHLY_DAY, EventRepeatRule.LUNAR_MONTHLY_FROM_END)
private fun LocalDate.toSolar(): Solar = Solar.fromYmd(year, monthValue, dayOfMonth)
private fun Solar.toLocalDate(): LocalDate = LocalDate.of(year, month, day)
