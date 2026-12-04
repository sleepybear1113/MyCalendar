package cn.sleepystar.mycalendar.data.model

import cn.sleepystar.mycalendar.util.monthLabel
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

enum class ThemeMode { LIGHT, DARK, SYSTEM }
enum class AppFontStyle { SYSTEM, SANS_SERIF, SERIF, MONOSPACE }
enum class HomeViewMode { MONTH, WEEK, DAY }
enum class WeekStartDay { MONDAY, SUNDAY }
enum class EventRepeatRule { NONE, DAILY, WEEKLY, MONTHLY, MONTHLY_FROM_END, YEARLY, LUNAR_MONTHLY, LUNAR_MONTHLY_DAY, LUNAR_MONTHLY_FROM_END }
enum class EventChangeScope { THIS_OCCURRENCE, ALL, THIS_AND_FOLLOWING }
enum class EventSyncState { LOCAL_ONLY, PENDING, SYNCED, FAILED }
enum class EventSourceType { LOCAL, SYSTEM_IMPORTED, THIRD_PARTY_IMPORTED }
enum class EventKind { NORMAL, BIRTHDAY, ANNIVERSARY, HOLIDAY }

// Per-event reminder channels are three independent switches on CalendarEvent
// (remindSystemCalendar / remindInApp / remindSystemClock).
enum class WidgetViewMode { MONTH, WEEK, DAY }
enum class WidgetClickBehavior { HOME, SPECIFIC_DATE, TODAY }
enum class PermissionState { UNKNOWN, GRANTED, DENIED }

data class CalendarEvent(
    val id: Long,
    val title: String,
    val description: String,
    val location: String?,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val allDay: Boolean,
    val colorArgb: Int,
    val kind: EventKind,
    val repeatRule: EventRepeatRule,
    val sourceType: EventSourceType,
    val readOnly: Boolean,
    val systemEventId: Long?,
    // 单个提前提醒分钟数：null = 不提醒，0 = 到点触发，N = 提前 N 分钟。
    val reminderMinute: Int?,
    // Three independent reminder channels: 系统级提醒(写系统日历提醒) / APP提醒(应用内通知栏) / 系统闹钟(写系统时钟一次性闹钟)。
    val remindSystemCalendar: Boolean = false,
    val remindInApp: Boolean = true,
    val remindSystemClock: Boolean = false,
    val excludedDates: Set<LocalDate>,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val repeatDay: Int? = null,
    val repeatUntil: LocalDate? = null,
    val allDayReminderTime: LocalTime = LocalTime.of(9, 0),
    val parentEventId: Long? = null,
    val originalOccurrenceDate: LocalDate? = null,
    val systemCalendarId: Long? = null,
    val systemRRule: String? = null,
    val systemRDate: String? = null,
    val systemOriginalStart: LocalDateTime? = null,
    val syncState: EventSyncState = EventSyncState.LOCAL_ONLY,
    val syncError: String? = null,
    val syncThroughDate: LocalDate? = null,
) {
    val isRepeating: Boolean get() = repeatRule != EventRepeatRule.NONE || !systemRRule.isNullOrBlank() || !systemRDate.isNullOrBlank() || (sourceType != EventSourceType.LOCAL && parentEventId != null)
    val durationMinutes: Long get() = java.time.Duration.between(start, end).toMinutes().coerceAtLeast(0)
    val sourceLabel: String get() = when (sourceType) {
        EventSourceType.LOCAL -> "本地事件"
        EventSourceType.SYSTEM_IMPORTED -> "系统日历事件"
        EventSourceType.THIRD_PARTY_IMPORTED -> "第三方日历事件"
    }
    val canEdit: Boolean get() = !readOnly && (sourceType == EventSourceType.LOCAL || systemEventId != null)
    val canDelete: Boolean get() = canEdit
}

data class CalendarEventInstance(
    val event: CalendarEvent,
    val occurrenceDate: LocalDate,
    val start: LocalDateTime,
    val end: LocalDateTime,
) {
    val id: Long get() = event.id
    val title: String get() = event.title
    val allDay: Boolean get() = event.allDay
    val colorArgb: Int get() = event.colorArgb
    val sourceType: EventSourceType get() = event.sourceType
    val repeatRule: EventRepeatRule get() = event.repeatRule
    val readOnly: Boolean get() = event.readOnly
    val canEdit: Boolean get() = event.canEdit
    val canDelete: Boolean get() = event.canDelete
}

data class CalendarReminder(
    val minutesBefore: Int,
    val method: String = "notification",
)

data class HolidayInfo(
    val date: LocalDate,
    val lunarText: String,
    val festivalText: String? = null,
    val traditionalFestivalText: String? = null,
    val gregorianFestivalText: String? = null,
    val solarTermText: String? = null,
    val holidayType: HolidayType = HolidayType.NONE,
    val holidayLabel: String? = null,
    val holidayName: String? = null,
    val workdayOverride: Boolean = false,
    val source: String = "local",
)

enum class HolidayType { HOLIDAY, WORKDAY, NONE }

data class HolidayRangeDto(
    val version: String,
    val generatedAt: String,
    val range: RangeDto,
    val days: List<HolidayDayDto>,
    val displayPriority: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
)

data class RangeDto(
    val startDate: String,
    val endDate: String,
)

data class HolidayDayDto(
    val date: String,
    val lunar: LunarDto,
    val solarTerm: SolarTermDto?,
    val festivals: List<FestivalDto>,
    val holiday: HolidayDto,
    val extra: HolidayExtraDto,
)

data class LunarDto(
    val yearLabel: String,
    val monthLabel: String,
    val dayLabel: String,
    val displayText: String,
)

data class SolarTermDto(
    val name: String,
    val priority: Int = 0,
)

data class FestivalDto(
    val name: String,
    val type: String,
    val priority: Int = 0,
)

data class HolidayDto(
    val type: String,
    val label: String?,
    val name: String?,
    val isOffDay: Boolean,
)

data class HolidayExtraDto(
    val workdayOverride: Boolean,
    val source: String,
)

data class WidgetInstanceConfig(
    val widgetId: Int,
    val viewMode: WidgetViewMode,
    val sizePreset: String,
    val transparency: Int,
    val showLunar: Boolean,
    val showHoliday: Boolean,
    val showWeekNumber: Boolean,
    val clickBehavior: WidgetClickBehavior,
    val targetDate: LocalDate?,
    val accentColorArgb: Int,
    val fontScale: Float = 1f,
    val dateFontScale: Float = 1f,
    val updatedAtEpochMillis: Long,
    val displayedMonth: LocalDate? = null,
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultHomeViewMode: HomeViewMode = HomeViewMode.MONTH,
    val weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    val showWeekNumber: Boolean = true,
    val showWeekNumberPrefix: Boolean = false,
    val showLunar: Boolean = true,
    val showHoliday: Boolean = true,
    val showWorkday: Boolean = true,
    val themePrimaryArgb: Int = 0xFF6750A4.toInt(),
    val surfaceContainerArgb: Int = 0xFFF2ECFB.toInt(),
    val selectedCellArgb: Int = 0xFFE6DFFF.toInt(),
    val accentArgb: Int = 0xFFD7E3FF.toInt(),
    val systemCalendarColorArgb: Int = 0xFF1D4ED8.toInt(),
    val thirdPartyCalendarColorArgb: Int = 0xFF0F766E.toInt(),
    val fontScale: Float = 1f,
    val dateFontScale: Float = 1f,
    val fontStyle: AppFontStyle = AppFontStyle.SYSTEM,
    val readSystemCalendarEnabled: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val writeSystemCalendarEnabled: Boolean = false,
    val systemCalendarPermission: PermissionState = PermissionState.UNKNOWN,
    val notificationPermission: PermissionState = PermissionState.UNKNOWN,
    val selectedSystemCalendarId: Long? = null,
)

fun Int.toArgbHex(): String = String.format("#%08X", this)

fun LocalDateTime.toEpochMillis(zoneId: ZoneId = ZoneId.systemDefault()): Long = atZone(zoneId).toInstant().toEpochMilli()
