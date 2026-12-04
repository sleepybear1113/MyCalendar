package cn.sleepystar.mycalendar.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.AppFontStyle
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.data.model.PermissionState
import cn.sleepystar.mycalendar.data.model.ThemeMode
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
        app.reminderScheduler.scheduleResync()
        if (!value) {
            app.calendarRepository.getAllEvents()
                .filter { it.canEdit }
                .forEach { app.reminderScheduler.cancelForEvent(it.id, listOfNotNull(it.reminderMinute)) }
        }
    }
    fun setWriteSystemCalendarEnabled(value: Boolean) = viewModelScope.launch {
        app.settingsRepository.updateWriteSystemCalendarEnabled(value)
        app.calendarRepository.setSystemEventsReadOnly(!value)
        if (value && app.settingsRepository.getCurrent().selectedSystemCalendarId != null) app.calendarRepository.syncLocalEventsToSystemCalendar()
    }
    fun setSystemCalendarPermission(value: cn.sleepystar.mycalendar.data.model.PermissionState) = viewModelScope.launch { app.settingsRepository.updateSystemCalendarPermission(value) }
    fun setNotificationPermission(value: cn.sleepystar.mycalendar.data.model.PermissionState) = viewModelScope.launch { app.settingsRepository.updateNotificationPermission(value) }
}
