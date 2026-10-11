package cn.sleepystar.mycalendar.util

import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class TimelinePlacement(
    val instance: CalendarEventInstance,
    val laneIndex: Int,
)

data class WeekBandSegment(
    val instance: CalendarEventInstance,
    val startIndex: Int,
    val endIndex: Int,
    val laneIndex: Int,
)

data class WeekBandLayout(
    val visibleSegments: List<WeekBandSegment>,
    val overflowCountByDate: Map<LocalDate, Int>,
)

fun buildMonthGrid(month: LocalDate, weekStartDay: WeekStartDay): List<List<LocalDate>> {
    val firstDay = month.withDayOfMonth(1)
    val offset = weekOffset(firstDay, weekStartDay)
    val gridStart = firstDay.minusDays(offset.toLong())
    return List(6) { weekIndex ->
        List(7) { dayIndex -> gridStart.plusDays((weekIndex * 7 + dayIndex).toLong()) }
    }
}

fun weekOffset(date: LocalDate, weekStartDay: WeekStartDay): Int {
    val dayOfWeek = date.dayOfWeek.value // Monday=1 ... Sunday=7
    return if (weekStartDay == WeekStartDay.MONDAY) {
        dayOfWeek - 1
    } else {
        dayOfWeek % 7
    }
}

fun weekDays(date: LocalDate, weekStartDay: WeekStartDay): List<LocalDate> {
    val start = date.minusDays(weekOffset(date, weekStartDay).toLong())
    return List(7) { start.plusDays(it.toLong()) }
}

fun monthLabel(date: LocalDate): String = "${date.year}年${date.monthValue}月"

fun formatDateTimeForUi(value: LocalDateTime, allDay: Boolean): String {
    val formatter = if (allDay) DateTimeFormatter.ofPattern("yyyy-MM-dd") else DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    return value.format(formatter)
}

fun formatDateForUi(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("yyyy年M月d日"))

fun defaultReminderMinute(kind: EventKind): Int? = when (kind) {
    EventKind.BIRTHDAY -> 0
    EventKind.ANNIVERSARY -> 60
    EventKind.HOLIDAY -> null
    EventKind.NORMAL -> 15
}

fun expandEventsForRange(
    events: List<CalendarEvent>,
    start: LocalDate,
    end: LocalDate,
): List<CalendarEventInstance> {
    if (events.isEmpty()) return emptyList()
    val result = mutableListOf<CalendarEventInstance>()
    events.forEach { event ->
        when (event.repeatRule) {
            EventRepeatRule.NONE -> {
                val occurrence = event.start.toLocalDate()
                if (occurrence in start..end || event.overlapsRange(start, end)) {
                    result += event.toInstance(occurrence, event.start, event.end)
                }
            }
            EventRepeatRule.DAILY, EventRepeatRule.WEEKLY, EventRepeatRule.MONTHLY, EventRepeatRule.YEARLY -> {
                var cursor = event.start.toLocalDate()
                // 按天步进的规则（每天/每周）直接算术快进到范围内首个发生日，避免为多年前
                // 创建的事件逐天空转。回退 spanDays 以保留可能跨入范围的长事件发生。
                // 每月/每年仍逐步迭代：plusMonths/plusYears 会对月末夹取，算术跳转会改变结果。
                val stepDays = when (event.repeatRule) {
                    EventRepeatRule.DAILY -> 1L
                    EventRepeatRule.WEEKLY -> 7L
                    else -> 0L
                }
                if (stepDays > 0L) {
                    val spanDays = ChronoUnit.DAYS.between(event.start.toLocalDate(), displayEndDate(event.start, event.end, event.allDay)).coerceAtLeast(0L)
                    val scanFrom = start.minusDays(spanDays)
                    if (cursor.isBefore(scanFrom)) {
                        val steps = (ChronoUnit.DAYS.between(cursor, scanFrom) + stepDays - 1) / stepDays
                        cursor = cursor.plusDays(steps * stepDays)
                    }
                }
                val rangeLimit = end.plusDays(1)
                while (cursor <= rangeLimit) {
                    val occurrenceStart = occurrenceStart(event, cursor)
                    val occurrenceEnd = occurrenceEnd(event, occurrenceStart)
                    val occurrenceEndDate = displayEndDate(occurrenceStart, occurrenceEnd, event.allDay)
                    if (cursor in start..end || occurrenceEndDate in start..end || (occurrenceStart.toLocalDate() <= end && occurrenceEndDate >= start)) {
                        if (!event.excludedDates.contains(cursor)) {
                            result += event.toInstance(cursor, occurrenceStart, occurrenceEnd)
                        }
                    }
                    cursor = nextOccurrenceDate(cursor, event.repeatRule)
                }
            }
        }
    }
    return result.sortedWith(compareBy<CalendarEventInstance> { it.start }.thenBy { it.end }.thenBy { it.event.id })
}

fun placeOverlappingEvents(instances: List<CalendarEventInstance>): List<TimelinePlacement> {
    if (instances.isEmpty()) return emptyList()
    val activeLanes = mutableListOf<LocalDateTime>()
    val placements = mutableListOf<TimelinePlacement>()
    instances.sortedWith(compareBy<CalendarEventInstance> { it.start }.thenBy { it.end }).forEach { instance ->
        val laneIndex = activeLanes.indexOfFirst { laneEnd -> !laneEnd.isAfter(instance.start) }
            .takeIf { it >= 0 } ?: activeLanes.size
        if (laneIndex == activeLanes.size) {
            activeLanes += instance.end
        } else {
            activeLanes[laneIndex] = instance.end
        }
        placements += TimelinePlacement(instance = instance, laneIndex = laneIndex)
    }
    return placements
}

fun mapInstancesByDate(
    instances: List<CalendarEventInstance>,
    start: LocalDate,
    end: LocalDate,
): Map<LocalDate, List<CalendarEventInstance>> {
    if (instances.isEmpty()) return emptyMap()
    val result = linkedMapOf<LocalDate, MutableList<CalendarEventInstance>>()
    instances.forEach { instance ->
        val visibleStart = maxOf(instance.start.toLocalDate(), start)
        val visibleEnd = minOf(displayEndDate(instance.start, instance.end, instance.allDay), end)
        var cursor = visibleStart
        while (!cursor.isAfter(visibleEnd)) {
            result.getOrPut(cursor) { mutableListOf() }.add(instance)
            cursor = cursor.plusDays(1)
        }
    }
    return result.mapValues { (_, value) ->
        value.sortedWith(
            compareByDescending<CalendarEventInstance> { it.allDay }
                .thenByDescending { java.time.Duration.between(it.start, it.end).toMinutes() }
                .thenBy { it.start }
                .thenBy { it.id }
        )
    }
}

fun buildWeekBandLayout(
    weekDates: List<LocalDate>,
    instances: List<CalendarEventInstance>,
    maxVisibleLanes: Int,
): WeekBandLayout {
    if (weekDates.isEmpty() || instances.isEmpty()) {
        return WeekBandLayout(emptyList(), emptyMap())
    }
    val weekStart = weekDates.first()
    val weekEnd = weekDates.last()
    val segments = instances
        .filter { instance ->
            val instanceStart = instance.start.toLocalDate()
            val instanceEnd = displayEndDate(instance.start, instance.end, instance.allDay)
            instanceStart <= weekEnd && instanceEnd >= weekStart
        }
        .sortedWith(
            compareByDescending<CalendarEventInstance> {
                Duration.between(it.start, it.end).toMinutes()
            }.thenBy { it.start }.thenBy { it.id }
        )
        .fold(mutableListOf<BooleanArray>() to mutableListOf<WeekBandSegment>()) { acc, instance ->
            val (lanes, mappedSegments) = acc
            val startIndex = weekDates.indexOfFirst { !it.isBefore(instance.start.toLocalDate()) }
                .takeIf { it >= 0 } ?: 0
            val endIndex = weekDates.indexOfLast { !it.isAfter(displayEndDate(instance.start, instance.end, instance.allDay)) }
                .takeIf { it >= 0 } ?: weekDates.lastIndex
            val laneIndex = lanes.indexOfFirst { occupied ->
                (startIndex..endIndex).none { occupied[it] }
            }.takeIf { it >= 0 } ?: lanes.size.also { lanes += BooleanArray(weekDates.size) }

            for (index in startIndex..endIndex) {
                lanes[laneIndex][index] = true
            }
            mappedSegments += WeekBandSegment(
                instance = instance,
                startIndex = startIndex,
                endIndex = endIndex,
                laneIndex = laneIndex,
            )
            lanes to mappedSegments
        }.second

    val visibleSegments = segments.filter { it.laneIndex < maxVisibleLanes }
    val overflowCountByDate = mutableMapOf<LocalDate, Int>()
    segments.filter { it.laneIndex >= maxVisibleLanes }.forEach { segment ->
        for (index in segment.startIndex..segment.endIndex) {
            overflowCountByDate[weekDates[index]] = (overflowCountByDate[weekDates[index]] ?: 0) + 1
        }
    }
    return WeekBandLayout(
        visibleSegments = visibleSegments,
        overflowCountByDate = overflowCountByDate,
    )
}

fun nextOccurrenceDate(date: LocalDate, repeatRule: EventRepeatRule): LocalDate = when (repeatRule) {
    EventRepeatRule.NONE -> date
    EventRepeatRule.DAILY -> date.plusDays(1)
    EventRepeatRule.WEEKLY -> date.plusWeeks(1)
    EventRepeatRule.MONTHLY -> date.plusMonths(1)
    EventRepeatRule.YEARLY -> date.plusYears(1)
}

fun occurrenceStart(event: CalendarEvent, occurrenceDate: LocalDate): LocalDateTime = if (event.allDay) {
    occurrenceDate.atStartOfDay()
} else {
    // atTime(LocalTime) already carries hour/minute/second/nano from the original start time.
    occurrenceDate.atTime(event.start.toLocalTime())
}

fun occurrenceEnd(event: CalendarEvent, occurrenceStart: LocalDateTime): LocalDateTime = if (event.allDay) {
    occurrenceStart.toLocalDate().atTime(23, 59)
} else {
    occurrenceStart.plus(Duration.between(event.start, event.end))
}

private fun CalendarEvent.toInstance(date: LocalDate, start: LocalDateTime, end: LocalDateTime): CalendarEventInstance =
    CalendarEventInstance(event = this, occurrenceDate = date, start = start, end = end)

private fun CalendarEvent.overlapsRange(start: LocalDate, end: LocalDate): Boolean {
    return !(displayEndDate(this.start, this.end, this.allDay).isBefore(start) || this.start.toLocalDate().isAfter(end))
}

private fun displayEndDate(start: LocalDateTime, end: LocalDateTime, allDay: Boolean): LocalDate =
    if (!allDay && end.toLocalTime() == java.time.LocalTime.MIDNIGHT && end.toLocalDate().isAfter(start.toLocalDate())) {
        end.toLocalDate().minusDays(1)
    } else {
        end.toLocalDate()
    }


