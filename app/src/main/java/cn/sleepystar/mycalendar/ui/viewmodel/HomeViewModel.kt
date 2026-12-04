package cn.sleepystar.mycalendar.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.util.buildMonthGrid
import cn.sleepystar.mycalendar.util.EventOccurrenceCache
import cn.sleepystar.mycalendar.util.inDateRange
import cn.sleepystar.mycalendar.util.weekDays
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(private val app: CalendarAppContainer) : ViewModel() {
    private val selectedDate = MutableStateFlow(LocalDate.now())
    // Navigation must not wait for recurrence expansion or an older data snapshot to finish.
    val navigationDate: StateFlow<LocalDate> = selectedDate.asStateFlow()
    private val currentViewMode = MutableStateFlow<HomeViewMode?>(null)
    private val monthHolidayMap = MutableStateFlow<Map<LocalDate, HolidayInfo>>(emptyMap())
    private val manualViewMode = MutableStateFlow(false)
    private val occurrences = EventOccurrenceCache()

    val uiState: StateFlow<HomeUiState> = combine(
        app.settingsRepository.settingsFlow,
        app.calendarRepository.eventsFlow,
        selectedDate,
        currentViewMode,
        monthHolidayMap,
    ) { settings, events, date, modeOverride, holidayMap ->
        val visibleEvents = if (settings.readSystemCalendarEnabled) events else {
            events.filterNot { it.sourceType.isCalendarImport() }
        }
        val effectiveMonth = date.withDayOfMonth(1)
        val viewMode = modeOverride ?: settings.defaultHomeViewMode
        val monthGrid = buildMonthGrid(effectiveMonth, settings.weekStartDay)
        val monthStart = monthGrid.first().first()
        val monthEnd = monthGrid.last().last()
        val monthInstances = occurrences.get(visibleEvents, monthStart, monthEnd)
        val selectedInstances = monthInstances.inDateRange(date, date)
        val weekRange = weekDays(date, settings.weekStartDay)
        val weekInstances = monthInstances.inDateRange(weekRange.first(), weekRange.last())
        HomeUiState(
            settings = settings,
            visibleEvents = visibleEvents,
            selectedDate = date,
            currentMonth = effectiveMonth,
            currentViewMode = viewMode,
            monthGrid = monthGrid,
            monthInstances = monthInstances,
            weekDates = weekRange,
            selectedDateInstances = selectedInstances,
            weekInstances = weekInstances,
            holidayMap = holidayMap,
            isLoading = false,
            showSystemBanner = !settings.readSystemCalendarEnabled,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch {
            app.settingsRepository.settingsFlow.collect { settings ->
                if (!manualViewMode.value) {
                    currentViewMode.value = settings.defaultHomeViewMode
                }
            }
        }
        viewModelScope.launch {
            combine(selectedDate, app.settingsRepository.settingsFlow, app.holidayRepository.revision) { date, settings, revision ->
                MonthLoadKey(date.withDayOfMonth(1), settings.weekStartDay, settings.readSystemCalendarEnabled, settings.writeSystemCalendarEnabled, revision)
            }.distinctUntilChanged().collectLatest { key ->
                val monthGrid = buildMonthGrid(key.month, key.weekStart)
                val monthStart = monthGrid.first().first()
                val monthEnd = monthGrid.last().last()
                // Keep prepared neighbors and publish once instead of shrinking then expanding the map.
                val previous = buildMonthGrid(key.month.minusMonths(1), key.weekStart).first().first()
                val next = buildMonthGrid(key.month.plusMonths(1), key.weekStart).last().last()
                monthHolidayMap.value = app.calendarRepository.getHolidayInfo(previous, next).associateBy { it.date }
                if (key.readSystem) {
                    app.calendarRepository.syncSystemEvents(monthStart, monthEnd)
                }
            }
        }
    }

    fun setSelectedDate(date: LocalDate) {
        selectedDate.value = date
    }

    fun setViewMode(mode: HomeViewMode) {
        manualViewMode.value = true
        currentViewMode.value = mode
    }

    fun goToday() {
        selectedDate.value = LocalDate.now()
    }

    fun jumpToMonth(month: YearMonth) {
        val currentDay = selectedDate.value.dayOfMonth.coerceAtMost(month.lengthOfMonth())
        selectedDate.value = month.atDay(currentDay)
    }

    fun goToPreviousPeriod() {
        moveByPeriod(offset = -1)
    }

    fun goToNextPeriod() {
        moveByPeriod(offset = 1)
    }

    private fun moveByPeriod(offset: Long) {
        when (currentViewMode.value ?: HomeViewMode.MONTH) {
            HomeViewMode.MONTH -> {
                val targetMonth = YearMonth.from(selectedDate.value).plusMonths(offset)
                val day = min(selectedDate.value.dayOfMonth, targetMonth.lengthOfMonth())
                selectedDate.value = targetMonth.atDay(day)
            }
            HomeViewMode.WEEK -> {
                selectedDate.value = selectedDate.value.plusWeeks(offset)
            }
            HomeViewMode.DAY -> {
                selectedDate.value = selectedDate.value.plusDays(offset)
            }
        }
    }
}

private fun EventSourceType.isCalendarImport(): Boolean = this != EventSourceType.LOCAL

private data class MonthLoadKey(val month: LocalDate, val weekStart: WeekStartDay, val readSystem: Boolean, val writeSystem: Boolean, val holidayRevision: Long)
