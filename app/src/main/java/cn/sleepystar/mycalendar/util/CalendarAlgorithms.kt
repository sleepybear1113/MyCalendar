package cn.sleepystar.mycalendar.util

import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import java.time.LocalDateTime

data class TimelinePlacement(
    val instance: CalendarEventInstance,
    val laneIndex: Int,
    val laneCount: Int = 1,
)

data class WeekBandSegment(
    val instance: CalendarEventInstance,
    val startIndex: Int,
    val endIndex: Int,
    val laneIndex: Int,
    val continuesBefore: Boolean = false,
    val continuesAfter: Boolean = false,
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

fun placeOverlappingEvents(instances: List<CalendarEventInstance>): List<TimelinePlacement> {
    if (instances.isEmpty()) return emptyList()
    val activeLanes = mutableListOf<LocalDateTime>()
    val placements = mutableListOf<TimelinePlacement>()
    var groupStart = 0
    var groupEnd = LocalDateTime.MIN
    fun finishGroup() {
        val count = activeLanes.size
        for (i in groupStart until placements.size) placements[i] = placements[i].copy(laneCount = count)
        groupStart = placements.size
        activeLanes.clear()
    }
    instances.sortedWith(compareBy<CalendarEventInstance> { it.start }.thenBy { it.end }).forEach { instance ->
        if (instance.start >= groupEnd) finishGroup()
        groupEnd = maxOf(groupEnd, instance.end)
        val laneIndex = activeLanes.indexOfFirst { laneEnd -> !laneEnd.isAfter(instance.start) }
            .takeIf { it >= 0 } ?: activeLanes.size
        if (laneIndex == activeLanes.size) {
            activeLanes += instance.end
        } else {
            activeLanes[laneIndex] = instance.end
        }
        placements += TimelinePlacement(instance = instance, laneIndex = laneIndex)
    }
    finishGroup()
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
    if (weekDates.isEmpty() || instances.isEmpty()) return WeekBandLayout(emptyList(), emptyMap())
    val weekStart = weekDates.first()
    val weekEnd = weekDates.last()
    val lanes = List(maxVisibleLanes.coerceAtLeast(0)) { BooleanArray(weekDates.size) }
    val visible = mutableListOf<WeekBandSegment>()
    val overflow = mutableMapOf<LocalDate, Int>()
    instances.filter { it.start.toLocalDate() <= weekEnd && displayEndDate(it.start, it.end, it.allDay) >= weekStart }
        .sortedWith(compareByDescending<CalendarEventInstance> { Duration.between(it.start, it.end).toMinutes() }
            .thenBy { it.start }.thenBy { it.id })
        .forEach { instance ->
            val first = maxOf(weekStart, instance.start.toLocalDate())
            val last = minOf(weekEnd, displayEndDate(instance.start, instance.end, instance.allDay))
            val startIndex = weekDates.indexOf(first)
            val endIndex = weekDates.indexOf(last)
            val lane = lanes.indexOfFirst { occupied -> (startIndex..endIndex).none { occupied[it] } }
            // Hidden lanes never affect visible first-fit placement. Count them without allocating/scanning N lanes.
            if (lane < 0) {
                for (index in startIndex..endIndex) {
                    val date = weekDates[index]
                    overflow[date] = (overflow[date] ?: 0) + 1
                }
            } else {
                for (index in startIndex..endIndex) lanes[lane][index] = true
                visible += WeekBandSegment(instance, startIndex, endIndex, lane,
                    instance.start.toLocalDate() < weekStart, displayEndDate(instance.start, instance.end, instance.allDay) > weekEnd)
            }
        }
    return WeekBandLayout(visible, overflow)
}
