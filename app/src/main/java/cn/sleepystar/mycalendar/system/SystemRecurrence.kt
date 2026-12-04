package cn.sleepystar.mycalendar.system

import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.util.isLunar
import cn.sleepystar.mycalendar.util.occurrenceDates
import cn.sleepystar.mycalendar.util.occurrenceStart
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

internal fun providerMillis(time: LocalDateTime, allDay: Boolean): Long =
    time.atZone(if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()).toInstant().toEpochMilli()

internal fun providerDate(time: LocalDateTime, allDay: Boolean): String = if (allDay) {
    time.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)
} else time.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneOffset.UTC)
    .format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"))

internal fun CalendarEvent.providerRule(): String? {
    if (repeatRule == EventRepeatRule.NONE) return systemRRule
    if (repeatRule.isLunar()) return null
    val rule = when (repeatRule) {
        EventRepeatRule.DAILY -> "FREQ=DAILY"
        EventRepeatRule.WEEKLY -> "FREQ=WEEKLY"
        EventRepeatRule.MONTHLY -> "FREQ=MONTHLY;BYMONTHDAY=${repeatDay ?: start.dayOfMonth}"
        EventRepeatRule.MONTHLY_FROM_END -> "FREQ=MONTHLY;BYMONTHDAY=-${repeatDay ?: 1}"
        EventRepeatRule.YEARLY -> "FREQ=YEARLY;BYMONTH=${start.monthValue};BYMONTHDAY=${start.dayOfMonth}"
        else -> return null
    }
    return rule + (repeatUntil?.let { ";UNTIL=${providerDate(it.atTime(23, 59, 59), allDay)}" } ?: "")
}

internal fun CalendarEvent.providerRDates(): String? = if (repeatRule.isLunar()) {
    occurrenceDates(copy(excludedDates = emptySet()), start.toLocalDate(), minOf(repeatUntil ?: LocalDate.MAX, maxOf(start.toLocalDate(), LocalDate.now()).plusYears(5)))
        .joinToString(",") { providerDate(occurrenceStart(this, it), allDay) }.ifBlank { null }
} else systemRDate

internal fun truncateRule(rule: String, before: LocalDateTime, allDay: Boolean): String =
    rule.split(';').filterNot { it.startsWith("UNTIL=") || it.startsWith("COUNT=") }
        .plus("UNTIL=${providerDate(if (allDay) before.minusDays(1) else before.minusSeconds(1), allDay)}").joinToString(";")
