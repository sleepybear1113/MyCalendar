package cn.sleepystar.mycalendar.data.repository

import cn.sleepystar.mycalendar.data.local.EventEntity
import cn.sleepystar.mycalendar.data.local.EventWithRelations
import cn.sleepystar.mycalendar.data.local.HolidayInfoEntity
import cn.sleepystar.mycalendar.data.local.WidgetConfigEntity
import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.data.model.EventSyncState
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.HolidayType
import cn.sleepystar.mycalendar.data.model.WidgetClickBehavior
import cn.sleepystar.mycalendar.data.model.WidgetInstanceConfig
import cn.sleepystar.mycalendar.data.model.WidgetViewMode
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.flow.map

internal fun EventWithRelations.toDomain(): CalendarEvent = event.toDomain(excludedDates.map { LocalDate.parse(it.dateIso) }.toSet())

internal fun EventEntity.toDomain(exclusions: Set<LocalDate> = emptySet()): CalendarEvent {
    val converter = DateTimeFormatter.ISO_LOCAL_DATE_TIME
    return CalendarEvent(
        id = id,
        title = title,
        description = description,
        location = location,
        start = LocalDateTime.parse(startIso, converter),
        end = LocalDateTime.parse(endIso, converter),
        allDay = allDay,
        colorArgb = colorArgb,
        kind = runCatching { EventKind.valueOf(kind) }.getOrDefault(EventKind.NORMAL),
        repeatRule = runCatching { EventRepeatRule.valueOf(repeatRule) }.getOrDefault(EventRepeatRule.NONE),
        sourceType = runCatching { EventSourceType.valueOf(sourceType) }.getOrDefault(EventSourceType.LOCAL),
        readOnly = readOnly,
        systemEventId = systemEventId,
        // 单个提醒：null = 不提醒，0 = 到点触发。不再回退成默认提醒；新建事件的默认值由 UI draft 负责。
        reminderMinute = reminderMinute,
        remindSystemCalendar = remindSystemCalendar,
        remindInApp = remindInApp,
        remindSystemClock = remindSystemClock,
        excludedDates = exclusions,
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis,
        repeatDay = repeatDay,
        repeatUntil = repeatUntilIso?.let(LocalDate::parse),
        allDayReminderTime = java.time.LocalTime.parse(allDayReminderTime),
        parentEventId = parentEventId,
        originalOccurrenceDate = originalOccurrenceDateIso?.let(LocalDate::parse),
        systemCalendarId = systemCalendarId,
        systemRRule = systemRRule,
        systemRDate = systemRDate,
        systemOriginalStart = systemOriginalStartIso?.let(LocalDateTime::parse),
        syncState = cn.sleepystar.mycalendar.data.model.EventSyncState.valueOf(syncState),
        syncError = syncError,
        syncThroughDate = syncThroughDateIso?.let(LocalDate::parse),
    )
}

internal fun HolidayInfoEntity.toDomain(): HolidayInfo = HolidayInfo(
    date = LocalDate.parse(dateIso),
    lunarText = lunarText,
    festivalText = festivalText,
    traditionalFestivalText = traditionalFestivalText,
    gregorianFestivalText = gregorianFestivalText,
    solarTermText = solarTermText,
    holidayType = runCatching { HolidayType.valueOf(holidayType) }.getOrDefault(HolidayType.NONE),
    holidayLabel = holidayLabel,
    holidayName = holidayName,
    workdayOverride = workdayOverride,
    source = source,
)

internal fun CalendarEvent.toEntity(): EventEntity = EventEntity(
    id = id,
    title = title,
    description = description,
    location = location,
    startIso = start.toString(),
    endIso = end.toString(),
    allDay = allDay,
    colorArgb = colorArgb,
    kind = kind.name,
    repeatRule = repeatRule.name,
    sourceType = sourceType.name,
    readOnly = readOnly,
    systemEventId = systemEventId,
    reminderMinute = reminderMinute,
    remindSystemCalendar = remindSystemCalendar,
    remindInApp = remindInApp,
    remindSystemClock = remindSystemClock,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
    repeatDay = repeatDay,
    repeatUntilIso = repeatUntil?.toString(),
    allDayReminderTime = allDayReminderTime.toString(),
    parentEventId = parentEventId,
    originalOccurrenceDateIso = originalOccurrenceDate?.toString(),
    systemCalendarId = systemCalendarId,
    systemRRule = systemRRule,
    systemRDate = systemRDate,
    systemOriginalStartIso = systemOriginalStart?.toString(),
    syncState = syncState.name,
    syncError = syncError,
    syncThroughDateIso = syncThroughDate?.toString(),
)

internal fun WidgetInstanceConfig.toEntity(): cn.sleepystar.mycalendar.data.local.WidgetConfigEntity = cn.sleepystar.mycalendar.data.local.WidgetConfigEntity(
    widgetId = widgetId,
    viewMode = viewMode.name,
    sizePreset = sizePreset,
    transparency = transparency,
    showLunar = showLunar,
    showHoliday = showHoliday,
    showWeekNumber = showWeekNumber,
    clickBehavior = clickBehavior.name,
    targetDateIso = targetDate?.toString(),
    accentColorArgb = accentColorArgb,
    fontScale = fontScale,
    dateFontScale = dateFontScale,
    updatedAtEpochMillis = updatedAtEpochMillis,
    displayedMonthIso = displayedMonth?.toString(),
)

internal fun cn.sleepystar.mycalendar.data.local.WidgetConfigEntity.toDomain(): WidgetInstanceConfig = WidgetInstanceConfig(
    widgetId = widgetId,
    viewMode = runCatching { WidgetViewMode.valueOf(viewMode) }.getOrDefault(WidgetViewMode.MONTH),
    sizePreset = sizePreset,
    transparency = transparency,
    showLunar = showLunar,
    showHoliday = showHoliday,
    showWeekNumber = showWeekNumber,
    clickBehavior = runCatching { WidgetClickBehavior.valueOf(clickBehavior) }.getOrDefault(WidgetClickBehavior.HOME),
    targetDate = targetDateIso?.let(LocalDate::parse),
    accentColorArgb = accentColorArgb,
    fontScale = fontScale,
    dateFontScale = dateFontScale,
    updatedAtEpochMillis = updatedAtEpochMillis,
    displayedMonth = displayedMonthIso?.let(LocalDate::parse),
)
