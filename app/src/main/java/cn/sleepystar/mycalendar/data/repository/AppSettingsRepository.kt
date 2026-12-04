package cn.sleepystar.mycalendar.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import cn.sleepystar.mycalendar.data.model.AppFontStyle
import cn.sleepystar.mycalendar.data.model.AppSettings
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.data.model.PermissionState
import cn.sleepystar.mycalendar.data.model.ThemeMode
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.ui.screens.toHundredthScale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appSettingsDataStore by preferencesDataStore(name = "app_settings")

class AppSettingsRepository(private val context: Context) {
    private val dataStore = context.appSettingsDataStore

    val settingsFlow: Flow<AppSettings> = dataStore.data.map { preferences ->
        // 单一默认实例，避免每个颜色/字号字段都重新构造一次 AppSettings。
        val defaults = AppSettings()
        AppSettings(
            themeMode = parseThemeMode(preferences[Keys.THEME_MODE]),
            defaultHomeViewMode = parseHomeViewMode(preferences[Keys.DEFAULT_HOME_VIEW_MODE]),
            weekStartDay = parseWeekStartDay(preferences[Keys.WEEK_START_DAY]),
            showWeekNumber = preferences[Keys.SHOW_WEEK_NUMBER] ?: true,
            showWeekNumberPrefix = preferences[Keys.SHOW_WEEK_NUMBER_PREFIX] ?: false,
            showLunar = preferences[Keys.SHOW_LUNAR] ?: true,
            showHoliday = preferences[Keys.SHOW_HOLIDAY] ?: true,
            showWorkday = preferences[Keys.SHOW_WORKDAY] ?: true,
            themePrimaryArgb = preferences[Keys.THEME_PRIMARY] ?: defaults.themePrimaryArgb,
            surfaceContainerArgb = preferences[Keys.SURFACE_CONTAINER] ?: defaults.surfaceContainerArgb,
            selectedCellArgb = preferences[Keys.SELECTED_CELL] ?: defaults.selectedCellArgb,
            accentArgb = preferences[Keys.ACCENT] ?: defaults.accentArgb,
            systemCalendarColorArgb = preferences[Keys.SYSTEM_CALENDAR_COLOR] ?: defaults.systemCalendarColorArgb,
            thirdPartyCalendarColorArgb = preferences[Keys.THIRD_PARTY_CALENDAR_COLOR] ?: defaults.thirdPartyCalendarColorArgb,
            fontScale = preferences[Keys.FONT_SCALE] ?: defaults.fontScale,
            dateFontScale = preferences[Keys.DATE_FONT_SCALE] ?: defaults.dateFontScale,
            fontStyle = parseFontStyle(preferences[Keys.FONT_STYLE]),
            readSystemCalendarEnabled = preferences[Keys.READ_SYSTEM_CALENDAR_ENABLED] ?: false,
            notificationsEnabled = preferences[Keys.NOTIFICATIONS_ENABLED] ?: false,
            writeSystemCalendarEnabled = preferences[Keys.WRITE_SYSTEM_CALENDAR_ENABLED] ?: false,
            systemCalendarPermission = parsePermissionState(preferences[Keys.SYSTEM_CALENDAR_PERMISSION]),
            notificationPermission = parsePermissionState(preferences[Keys.NOTIFICATION_PERMISSION]),
            selectedSystemCalendarId = preferences[Keys.SELECTED_CALENDAR_ID],
        )
    }

    suspend fun getCurrent(): AppSettings = settingsFlow.first()
    suspend fun updateSelectedSystemCalendar(value: Long?) = dataStore.edit {
        if (value == null) it.remove(Keys.SELECTED_CALENDAR_ID) else it[Keys.SELECTED_CALENDAR_ID] = value
    }

    suspend fun updateThemeMode(value: ThemeMode) = dataStore.edit { it[Keys.THEME_MODE] = value.name }
    suspend fun updateDefaultHomeViewMode(value: HomeViewMode) = dataStore.edit { it[Keys.DEFAULT_HOME_VIEW_MODE] = value.name }
    suspend fun updateWeekStartDay(value: WeekStartDay) = dataStore.edit { it[Keys.WEEK_START_DAY] = value.name }
    suspend fun updateShowWeekNumber(value: Boolean) = dataStore.edit { it[Keys.SHOW_WEEK_NUMBER] = value }
    suspend fun updateShowWeekNumberPrefix(value: Boolean) = dataStore.edit { it[Keys.SHOW_WEEK_NUMBER_PREFIX] = value }
    suspend fun updateShowLunar(value: Boolean) = dataStore.edit { it[Keys.SHOW_LUNAR] = value }
    suspend fun updateShowHoliday(value: Boolean) = dataStore.edit { it[Keys.SHOW_HOLIDAY] = value }
    suspend fun updateShowWorkday(value: Boolean) = dataStore.edit { it[Keys.SHOW_WORKDAY] = value }
    suspend fun updateThemePrimary(value: Int) = dataStore.edit { it[Keys.THEME_PRIMARY] = value }
    suspend fun updateSurfaceContainer(value: Int) = dataStore.edit { it[Keys.SURFACE_CONTAINER] = value }
    suspend fun updateSelectedCell(value: Int) = dataStore.edit { it[Keys.SELECTED_CELL] = value }
    suspend fun updateAccent(value: Int) = dataStore.edit { it[Keys.ACCENT] = value }
    suspend fun updateSystemCalendarColor(value: Int) = dataStore.edit { it[Keys.SYSTEM_CALENDAR_COLOR] = value }
    suspend fun updateThirdPartyCalendarColor(value: Int) = dataStore.edit { it[Keys.THIRD_PARTY_CALENDAR_COLOR] = value }
    suspend fun updateFontScale(value: Float) = dataStore.edit { it[Keys.FONT_SCALE] = value.toHundredthScale() }
    suspend fun updateDateFontScale(value: Float) = dataStore.edit { it[Keys.DATE_FONT_SCALE] = value.toHundredthScale() }
    suspend fun updateFontStyle(value: AppFontStyle) = dataStore.edit { it[Keys.FONT_STYLE] = value.name }
    suspend fun updateReadSystemCalendarEnabled(value: Boolean) = dataStore.edit { it[Keys.READ_SYSTEM_CALENDAR_ENABLED] = value }
    suspend fun updateNotificationsEnabled(value: Boolean) = dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = value }
    suspend fun updateWriteSystemCalendarEnabled(value: Boolean) = dataStore.edit { it[Keys.WRITE_SYSTEM_CALENDAR_ENABLED] = value }
    suspend fun updateSystemCalendarPermission(value: PermissionState) = dataStore.edit { it[Keys.SYSTEM_CALENDAR_PERMISSION] = value.name }
    suspend fun updateNotificationPermission(value: PermissionState) = dataStore.edit { it[Keys.NOTIFICATION_PERMISSION] = value.name }

    private fun parseThemeMode(value: String?) = runCatching { ThemeMode.valueOf(value ?: ThemeMode.SYSTEM.name) }.getOrDefault(ThemeMode.SYSTEM)
    private fun parseHomeViewMode(value: String?) = runCatching { HomeViewMode.valueOf(value ?: HomeViewMode.MONTH.name) }.getOrDefault(HomeViewMode.MONTH)
    private fun parseWeekStartDay(value: String?) = runCatching { WeekStartDay.valueOf(value ?: WeekStartDay.MONDAY.name) }.getOrDefault(WeekStartDay.MONDAY)
    private fun parsePermissionState(value: String?) = runCatching { PermissionState.valueOf(value ?: PermissionState.UNKNOWN.name) }.getOrDefault(PermissionState.UNKNOWN)
    private fun parseFontStyle(value: String?) = runCatching { AppFontStyle.valueOf(value ?: AppFontStyle.SYSTEM.name) }.getOrDefault(AppFontStyle.SYSTEM)
    private fun Float.toHundredthScale(): Float = (kotlin.math.round(this * 100f) / 100f).coerceIn(0.8f, 1.4f)

    private object Keys {
        val SELECTED_CALENDAR_ID = longPreferencesKey("selected_calendar_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_HOME_VIEW_MODE = stringPreferencesKey("default_home_view_mode")
        val WEEK_START_DAY = stringPreferencesKey("week_start_day")
        val SHOW_WEEK_NUMBER = booleanPreferencesKey("show_week_number")
        val SHOW_WEEK_NUMBER_PREFIX = booleanPreferencesKey("show_week_number_prefix")
        val SHOW_LUNAR = booleanPreferencesKey("show_lunar")
        val SHOW_HOLIDAY = booleanPreferencesKey("show_holiday")
        val SHOW_WORKDAY = booleanPreferencesKey("show_workday")
        val THEME_PRIMARY = intPreferencesKey("theme_primary")
        val SURFACE_CONTAINER = intPreferencesKey("surface_container")
        val SELECTED_CELL = intPreferencesKey("selected_cell")
        val ACCENT = intPreferencesKey("accent")
        val SYSTEM_CALENDAR_COLOR = intPreferencesKey("system_calendar_color")
        val THIRD_PARTY_CALENDAR_COLOR = intPreferencesKey("third_party_calendar_color")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val DATE_FONT_SCALE = floatPreferencesKey("date_font_scale")
        val FONT_STYLE = stringPreferencesKey("font_style")
        val READ_SYSTEM_CALENDAR_ENABLED = booleanPreferencesKey("read_system_calendar_enabled")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val WRITE_SYSTEM_CALENDAR_ENABLED = booleanPreferencesKey("write_system_calendar_enabled")
        val SYSTEM_CALENDAR_PERMISSION = stringPreferencesKey("system_calendar_permission")
        val NOTIFICATION_PERMISSION = stringPreferencesKey("notification_permission")
    }
}
