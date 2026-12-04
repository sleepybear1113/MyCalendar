package cn.sleepystar.mycalendar.ui.viewmodel

import androidx.lifecycle.ViewModel
import cn.sleepystar.mycalendar.data.model.AppSettings
import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import java.time.LocalDate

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
