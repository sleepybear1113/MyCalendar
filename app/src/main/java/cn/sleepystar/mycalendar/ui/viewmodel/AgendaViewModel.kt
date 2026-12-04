package cn.sleepystar.mycalendar.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.util.expandEventsForRange
import cn.sleepystar.mycalendar.util.mapInstancesByDate
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
                    (query.isBlank() || listOf(event.title, event.description, event.location.orEmpty()).joinToString(" ").lowercase().contains(query))
            }
        val groups = mapInstancesByDate(expanded, rangeStart, rangeEnd).toSortedMap().map { (date, items) ->
            AgendaGroupUi(
                date = date,
                title = date.format(java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日")),
                weekLabel = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.CHINA),
                items = items,
            )
        }
        AgendaUiState(filters = filter, groups = groups, totalCount = expanded.size, isLoading = false)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AgendaUiState())

    init {
        viewModelScope.launch {
            combine(filters, app.settingsRepository.settingsFlow) { filter, settings ->
                Triple(filter.startDate ?: LocalDate.now().minusYears(1), filter.endDate ?: LocalDate.now().plusYears(1), settings.readSystemCalendarEnabled)
            }.distinctUntilChanged().collectLatest { (start, end, enabled) ->
                if (enabled && end >= start) app.calendarRepository.syncSystemEvents(start, end)
            }
        }
    }

    fun updateQuery(value: String) = filters.update { it.copy(query = value) }
    fun updateDateRange(start: LocalDate?, end: LocalDate?) = filters.update { it.copy(startDate = start, endDate = end) }
    fun updateSourceFilter(value: String) = filters.update { it.copy(sourceFilter = value) }
    fun updateKindFilter(value: String) = filters.update { it.copy(kindFilter = value) }
    fun updateColorFilter(value: Int?) = filters.update { it.copy(colorFilter = value) }
    fun resetFilters() {
        filters.value = AgendaFilters()
    }
}

private fun EventSourceType.isCalendarImport(): Boolean = this != EventSourceType.LOCAL
