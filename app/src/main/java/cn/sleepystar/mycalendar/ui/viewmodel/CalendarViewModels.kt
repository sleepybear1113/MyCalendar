package cn.sleepystar.mycalendar.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.AppSettings
import cn.sleepystar.mycalendar.data.model.AppFontStyle
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.ThemeMode
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.util.TimelinePlacement
import cn.sleepystar.mycalendar.util.buildMonthGrid
import cn.sleepystar.mycalendar.util.expandEventsForRange
import cn.sleepystar.mycalendar.util.mapInstancesByDate
import cn.sleepystar.mycalendar.util.placeOverlappingEvents
import cn.sleepystar.mycalendar.util.weekDays
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.min

inline fun <reified T : ViewModel> simpleViewModelFactory(crossinline creator: () -> T): androidx.lifecycle.ViewModelProvider.Factory =
    object : androidx.lifecycle.ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
    }

data class HomeUiState(
    val settings: AppSettings = AppSettings(),
    val visibleEvents: List<cn.sleepystar.mycalendar.data.model.CalendarEvent> = emptyList(),
    val selectedDate: LocalDate = LocalDate.now(),
    val currentMonth: LocalDate = LocalDate.now().withDayOfMonth(1),
    val currentViewMode: HomeViewMode = HomeViewMode.MONTH,
    val monthGrid: List<List<LocalDate>> = emptyList(),
    val monthInstances: List<CalendarEventInstance> = emptyList(),
    val weekDates: List<LocalDate> = emptyList(),
    val selectedDateInstances: List<CalendarEventInstance> = emptyList(),
    val weekInstances: List<CalendarEventInstance> = emptyList(),
    val monthInstancesByDate: Map<LocalDate, List<CalendarEventInstance>> = emptyMap(),
    val dayPlacements: List<TimelinePlacement> = emptyList(),
    val monthCounts: Map<LocalDate, Int> = emptyMap(),
    val holidayMap: Map<LocalDate, HolidayInfo> = emptyMap(),
    val isLoading: Boolean = true,
    val showSystemBanner: Boolean = false,
)

data class AgendaFilters(
    val query: String = "",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val sourceFilter: String = "ALL",
    val kindFilter: String = "ALL",
    val colorFilter: Int? = null,
)

data class AgendaGroupUi(
    val date: LocalDate,
    val title: String,
    val weekLabel: String,
    val items: List<CalendarEventInstance>,
)

data class AgendaUiState(
    val filters: AgendaFilters = AgendaFilters(),
    val groups: List<AgendaGroupUi> = emptyList(),
    val totalCount: Int = 0,
    val isLoading: Boolean = true,
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
)

class HomeViewModel(private val app: CalendarAppContainer) : ViewModel() {
    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val currentViewMode = MutableStateFlow<HomeViewMode?>(null)
    private val monthHolidayMap = MutableStateFlow<Map<LocalDate, HolidayInfo>>(emptyMap())
    private val manualViewMode = MutableStateFlow(false)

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
        val monthInstances = expandEventsForRange(visibleEvents, monthStart, monthEnd)
        val monthInstancesByDate = mapInstancesByDate(monthInstances, monthStart, monthEnd)
        val selectedInstances = expandEventsForRange(visibleEvents, date, date)
        val weekRange = weekDays(date, settings.weekStartDay)
        val weekInstances = expandEventsForRange(visibleEvents, weekRange.first(), weekRange.last())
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
            monthInstancesByDate = monthInstancesByDate,
            dayPlacements = placeOverlappingEvents(selectedInstances.filter { !it.allDay }),
            monthCounts = monthInstancesByDate.mapValues { it.value.size },
            holidayMap = holidayMap,
            isLoading = false,
            showSystemBanner = !settings.readSystemCalendarEnabled,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch {
            app.settingsRepository.settingsFlow.collect { settings ->
                if (!manualViewMode.value) {
                    currentViewMode.value = settings.defaultHomeViewMode
                }
            }
        }
        viewModelScope.launch {
            combine(selectedDate, app.settingsRepository.settingsFlow) { date, settings -> date to settings }
                .collectLatest { (date, settings) ->
                val monthGrid = buildMonthGrid(date.withDayOfMonth(1), settings.weekStartDay)
                val monthStart = monthGrid.first().first()
                val monthEnd = monthGrid.last().last()
                monthHolidayMap.value = app.calendarRepository.getHolidayInfo(monthStart, monthEnd).associateBy { it.date }
                if (settings.readSystemCalendarEnabled) {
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

class AgendaViewModel(private val app: CalendarAppContainer) : ViewModel() {
    private val filters = MutableStateFlow(AgendaFilters())

    val uiState: StateFlow<AgendaUiState> = combine(
        app.settingsRepository.settingsFlow,
        app.calendarRepository.eventsFlow,
        filters,
    ) { settings, events, filter ->
        val visibleEvents = if (settings.readSystemCalendarEnabled) events else {
            events.filterNot { it.sourceType.isCalendarImport() }
        }
        val rangeStart = filter.startDate ?: LocalDate.now().minusYears(1)
        val rangeEnd = filter.endDate ?: LocalDate.now().plusYears(1)
        val query = filter.query.trim().lowercase()
        val expanded = expandEventsForRange(visibleEvents, rangeStart, rangeEnd)
            .filter { instance ->
                val event = instance.event
                when (filter.sourceFilter) {
                    "LOCAL" -> event.sourceType == EventSourceType.LOCAL
                    "SYSTEM" -> event.sourceType.isCalendarImport()
                    else -> true
                } && when (filter.kindFilter) {
                    "ALL_DAY" -> event.allDay
                    "BIRTHDAY" -> event.kind == EventKind.BIRTHDAY
                    "ANNIVERSARY" -> event.kind == EventKind.ANNIVERSARY
                    "HOLIDAY" -> event.kind == EventKind.HOLIDAY
                    "NORMAL" -> event.kind == EventKind.NORMAL
                    else -> true
                } && (filter.colorFilter == null || filter.colorFilter == event.colorArgb) &&
                    (query.isBlank() || listOf(event.title, event.description, event.location.orEmpty()).joinToString(" ").lowercase().contains(query)) &&
                    instance.occurrenceDate >= rangeStart && instance.occurrenceDate <= rangeEnd
            }
        val groups = expanded.groupBy { it.occurrenceDate }.toSortedMap().map { (date, items) ->
            AgendaGroupUi(
                date = date,
                title = date.format(java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日")),
                weekLabel = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.CHINA),
                items = items,
            )
        }
        AgendaUiState(filters = filter, groups = groups, totalCount = expanded.size, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AgendaUiState())

    fun updateQuery(value: String) = filters.update { it.copy(query = value) }
    fun updateDateRange(start: LocalDate?, end: LocalDate?) = filters.update { it.copy(startDate = start, endDate = end) }
    fun updateSourceFilter(value: String) = filters.update { it.copy(sourceFilter = value) }
    fun updateKindFilter(value: String) = filters.update { it.copy(kindFilter = value) }
    fun updateColorFilter(value: Int?) = filters.update { it.copy(colorFilter = value) }
    fun resetFilters() {
        filters.value = AgendaFilters()
    }
}

class SettingsViewModel(private val app: CalendarAppContainer) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = app.settingsRepository.settingsFlow
        .map { SettingsUiState(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setThemeMode(value: ThemeMode) = viewModelScope.launch { app.settingsRepository.updateThemeMode(value) }
    fun setDefaultHomeViewMode(value: HomeViewMode) = viewModelScope.launch { app.settingsRepository.updateDefaultHomeViewMode(value) }
    fun setWeekStartDay(value: WeekStartDay) = viewModelScope.launch { app.settingsRepository.updateWeekStartDay(value) }
    fun setShowWeekNumber(value: Boolean) = viewModelScope.launch { app.settingsRepository.updateShowWeekNumber(value) }
    fun setShowWeekNumberPrefix(value: Boolean) = viewModelScope.launch { app.settingsRepository.updateShowWeekNumberPrefix(value) }
    fun setShowLunar(value: Boolean) = viewModelScope.launch { app.settingsRepository.updateShowLunar(value) }
    fun setShowHoliday(value: Boolean) = viewModelScope.launch { app.settingsRepository.updateShowHoliday(value) }
    fun setShowWorkday(value: Boolean) = viewModelScope.launch { app.settingsRepository.updateShowWorkday(value) }
    fun setThemePrimary(value: Int) = viewModelScope.launch { app.settingsRepository.updateThemePrimary(value) }
    fun setSurfaceContainer(value: Int) = viewModelScope.launch { app.settingsRepository.updateSurfaceContainer(value) }
    fun setSelectedCell(value: Int) = viewModelScope.launch { app.settingsRepository.updateSelectedCell(value) }
    fun setAccent(value: Int) = viewModelScope.launch { app.settingsRepository.updateAccent(value) }
    fun setSystemCalendarColor(value: Int) = viewModelScope.launch { app.settingsRepository.updateSystemCalendarColor(value) }
    fun setThirdPartyCalendarColor(value: Int) = viewModelScope.launch { app.settingsRepository.updateThirdPartyCalendarColor(value) }
    fun setFontScale(value: Float) = viewModelScope.launch { app.settingsRepository.updateFontScale(value) }
    fun setDateFontScale(value: Float) = viewModelScope.launch { app.settingsRepository.updateDateFontScale(value) }
    fun setFontStyle(value: AppFontStyle) = viewModelScope.launch { app.settingsRepository.updateFontStyle(value) }
    fun setReadSystemCalendarEnabled(value: Boolean) = viewModelScope.launch { app.settingsRepository.updateReadSystemCalendarEnabled(value) }
    fun setNotificationsEnabled(value: Boolean) = viewModelScope.launch {
        app.settingsRepository.updateNotificationsEnabled(value)
        if (!value) {
            app.calendarRepository.getAllEvents()
                .filter { it.canEdit }
                .forEach { app.reminderScheduler.cancelForEvent(it.id, listOfNotNull(it.reminderMinute)) }
        }
    }
    fun setWriteSystemCalendarEnabled(value: Boolean) = viewModelScope.launch {
        app.settingsRepository.updateWriteSystemCalendarEnabled(value)
        app.calendarRepository.setSystemEventsReadOnly(!value)
        if (value) app.calendarRepository.syncLocalEventsToSystemCalendar()
    }
    fun setSystemCalendarPermission(value: cn.sleepystar.mycalendar.data.model.PermissionState) = viewModelScope.launch { app.settingsRepository.updateSystemCalendarPermission(value) }
    fun setNotificationPermission(value: cn.sleepystar.mycalendar.data.model.PermissionState) = viewModelScope.launch { app.settingsRepository.updateNotificationPermission(value) }
}

private fun EventSourceType.isCalendarImport(): Boolean = this != EventSourceType.LOCAL



