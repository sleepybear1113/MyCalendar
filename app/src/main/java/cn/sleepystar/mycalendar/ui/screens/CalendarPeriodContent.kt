package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.ui.components.DayTimeline
import cn.sleepystar.mycalendar.ui.components.MonthGrid
import cn.sleepystar.mycalendar.ui.components.WeekStrip
import cn.sleepystar.mycalendar.ui.viewmodel.HomeUiState
import cn.sleepystar.mycalendar.util.buildMonthGrid
import cn.sleepystar.mycalendar.util.expandEventsForRange
import cn.sleepystar.mycalendar.util.weekDays
import java.time.LocalDate

@Composable
internal fun CalendarPeriodContent(
    state: HomeUiState,
    pageDate: LocalDate,
    onDateClick: (LocalDate) -> Unit,
    onEventClick: (CalendarEventInstance) -> Unit,
) {
    val isCurrentPage = pageDate == state.selectedDate
    val holidayMap = state.holidayMap
    val currentInstances = when (state.currentViewMode) {
        HomeViewMode.MONTH -> state.monthInstances
        HomeViewMode.WEEK -> state.weekInstances
        HomeViewMode.DAY -> state.selectedDateInstances
    }
    val periodStart = when (state.currentViewMode) {
        HomeViewMode.MONTH -> pageDate.withDayOfMonth(1)
        HomeViewMode.WEEK -> weekDays(pageDate, state.settings.weekStartDay).first()
        HomeViewMode.DAY -> pageDate
    }
    // Keep prepared events when this page becomes current or a neighbor again.
    // The selected day within a month and page role do not change its recurrence range.
    val adjacentInstances by produceState<List<CalendarEventInstance>>(
        initialValue = if (isCurrentPage) currentInstances else emptyList(),
        key1 = periodStart, key2 = state.currentViewMode,
        key3 = state.visibleEvents to state.settings.weekStartDay,
    ) {
        value = if (isCurrentPage) currentInstances else withContext(Dispatchers.Default) {
            val range = when (state.currentViewMode) {
                HomeViewMode.MONTH -> buildMonthGrid(periodStart, state.settings.weekStartDay).flatten()
                HomeViewMode.WEEK -> weekDays(periodStart, state.settings.weekStartDay)
                HomeViewMode.DAY -> listOf(periodStart)
            }
            expandEventsForRange(state.visibleEvents, range.first(), range.last())
        }
    }
    val instances = if (isCurrentPage) currentInstances else adjacentInstances
    when (state.currentViewMode) {
        HomeViewMode.MONTH -> {
            val displayedMonth = pageDate.withDayOfMonth(1)
            val grid = remember(displayedMonth, state.settings.weekStartDay) { buildMonthGrid(displayedMonth, state.settings.weekStartDay) }
            MonthGrid(
                grid = grid,
                displayedMonth = displayedMonth,
                selectedDate = pageDate,
                monthInstances = instances,
                holidayMap = holidayMap,
                showWeekNumber = state.settings.showWeekNumber,
                showWeekNumberPrefix = state.settings.showWeekNumberPrefix,
                weekStartDay = state.settings.weekStartDay,
                showLunar = state.settings.showLunar,
                showHoliday = state.settings.showHoliday,
                showWorkday = state.settings.showWorkday,
                dateFontScale = state.settings.dateFontScale,
                onDateClick = onDateClick,
            )
        }
        HomeViewMode.WEEK -> {
            val week = remember(pageDate, state.settings.weekStartDay) { weekDays(pageDate, state.settings.weekStartDay) }
            WeekStrip(
                weekDates = week,
                selectedDate = pageDate,
                instances = instances,
                holidayMap = holidayMap,
                showWeekNumber = state.settings.showWeekNumber,
                showWeekNumberPrefix = state.settings.showWeekNumberPrefix,
                weekStartDay = state.settings.weekStartDay,
                showLunar = state.settings.showLunar,
                showHoliday = state.settings.showHoliday,
                showWorkday = state.settings.showWorkday,
                dateFontScale = state.settings.dateFontScale,
                onDateClick = onDateClick,
                onEventClick = onEventClick,
            )
        }
        HomeViewMode.DAY -> {
            DayTimeline(
                selectedDate = pageDate,
                instances = instances,
                holidayMap = holidayMap,
                showLunar = state.settings.showLunar,
                showHoliday = state.settings.showHoliday,
                showWorkday = state.settings.showWorkday,
                onEventClick = onEventClick,
            )
        }
    }
}


