package cn.sleepystar.mycalendar.data.repository

import android.content.Context
import cn.sleepystar.mycalendar.data.local.AppDatabase
import cn.sleepystar.mycalendar.data.local.EventEntity
import cn.sleepystar.mycalendar.data.local.EventExcludedDateEntity
import cn.sleepystar.mycalendar.data.local.EventWithRelations
import cn.sleepystar.mycalendar.data.local.HolidayInfoEntity
import cn.sleepystar.mycalendar.data.provider.CalendarDataAssetProvider
import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.HolidayType
import cn.sleepystar.mycalendar.data.model.WidgetClickBehavior
import cn.sleepystar.mycalendar.data.model.WidgetInstanceConfig
import cn.sleepystar.mycalendar.data.model.WidgetViewMode
import cn.sleepystar.mycalendar.reminder.ReminderScheduler
import cn.sleepystar.mycalendar.system.SystemCalendarDataSource
import cn.sleepystar.mycalendar.widget.CalendarWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

interface CalendarRepository {
    val eventsFlow: Flow<List<CalendarEvent>>
    suspend fun getEvent(eventId: Long): CalendarEvent?
    suspend fun getAllEvents(): List<CalendarEvent>
    suspend fun seedIfEmpty()
    suspend fun saveEvent(event: CalendarEvent): Long
    suspend fun deleteEvent(eventId: Long): CalendarEvent?
    suspend fun deleteOccurrence(eventId: Long, occurrenceDate: LocalDate): CalendarEvent?
    suspend fun restoreEvent(event: CalendarEvent)
    suspend fun syncSystemEvents(start: LocalDate, end: LocalDate, notifyWidgets: Boolean = true)
    suspend fun setSystemEventsReadOnly(readOnly: Boolean)
    suspend fun syncLocalEventsToSystemCalendar()
    suspend fun getHolidayInfo(start: LocalDate, end: LocalDate): List<HolidayInfo>
    suspend fun upsertWidgetConfig(config: WidgetInstanceConfig)
    suspend fun getWidgetConfig(widgetId: Int): WidgetInstanceConfig?
    suspend fun getAllWidgetConfigs(): List<WidgetInstanceConfig>
    suspend fun deleteWidgetConfig(widgetId: Int)
}

class DefaultCalendarRepository(
    private val context: Context,
    private val database: AppDatabase,
    private val settingsRepository: AppSettingsRepository,
    private val systemCalendarDataSource: SystemCalendarDataSource,
    private val calendarDataAssetProvider: CalendarDataAssetProvider,
    private val reminderScheduler: ReminderScheduler,
) : CalendarRepository {
    private val eventDao = database.eventDao()
    private val holidayDao = database.holidayDao()
    private val widgetConfigDao = database.widgetConfigDao()

    override val eventsFlow: Flow<List<CalendarEvent>> = eventDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    override suspend fun getEvent(eventId: Long): CalendarEvent? = withContext(Dispatchers.IO) {
        eventDao.getByIdOnce(eventId)?.let { entity ->
            val exclusions = eventDao.getExcludedDatesOnce(entity.id).map { LocalDate.parse(it.dateIso) }.toSet()
            entity.toDomain(exclusions)
        }
    }

    override suspend fun getAllEvents(): List<CalendarEvent> = withContext(Dispatchers.IO) {
        eventDao.getAllOnce().map { entity ->
            val exclusions = eventDao.getExcludedDatesOnce(entity.id).map { LocalDate.parse(it.dateIso) }.toSet()
            entity.toDomain(exclusions)
        }
    }

    override suspend fun seedIfEmpty() = withContext(Dispatchers.IO) {
        // 仅初始化资产文件中的节日/节气数据，不再内置演示事件
        ensureHolidaySeeded()
    }

    override suspend fun saveEvent(event: CalendarEvent): Long = withContext(Dispatchers.IO) {
        val settings = settingsRepository.getCurrent()
        val canWriteSystemCalendar = settings.writeSystemCalendarEnabled && systemCalendarDataSource.hasWritePermission()
        val synchronizedEvent = when {
            event.sourceType.isCalendarImport() && !canWriteSystemCalendar -> return@withContext event.id
            event.sourceType.isCalendarImport() -> {
                val systemId = systemCalendarDataSource.saveEvent(event) ?: return@withContext event.id
                event.copy(systemEventId = systemId, readOnly = false)
            }
            canWriteSystemCalendar -> {
                // A local event keeps its positive Room ID and stores the provider ID separately.
                systemCalendarDataSource.saveEvent(event)?.let { event.copy(systemEventId = it) } ?: event
            }
            else -> event
        }
        val previousReminderMinute = if (synchronizedEvent.id != 0L) {
            eventDao.getByIdOnce(synchronizedEvent.id)?.reminderMinute
        } else {
            null
        }
        val entity = synchronizedEvent.toEntity()
        val eventId = eventDao.upsertFull(
            entity,
            excludedDates = synchronizedEvent.excludedDates.map { date -> EventExcludedDateEntity(eventId = entity.id, dateIso = date.toString()) },
        )
        // First cancel removed/changed slots. System-imported events are read-only and never own alarms.
        reminderScheduler.cancelForEvent(eventId, listOfNotNull(previousReminderMinute, synchronizedEvent.reminderMinute))
        if (synchronizedEvent.sourceType == EventSourceType.LOCAL && !synchronizedEvent.readOnly && settings.notificationsEnabled) {
            reminderScheduler.scheduleEvent(synchronizedEvent.copy(id = eventId))
        }
        if (synchronizedEvent.sourceType == EventSourceType.LOCAL && !synchronizedEvent.readOnly) {
            // The system Clock alarm is independent of the in-app notification switch; it is only
            // reliable within the next 24h, which scheduleSystemClockAlarm enforces internally.
            reminderScheduler.scheduleSystemClockAlarm(synchronizedEvent.copy(id = eventId))
        }
        CalendarWidgetProvider.requestUpdate(context)
        eventId
    }

    override suspend fun deleteEvent(eventId: Long): CalendarEvent? = withContext(Dispatchers.IO) {
        val snapshot = eventDao.getByIdOnce(eventId)?.let { entity ->
            val exclusions = eventDao.getExcludedDatesOnce(entity.id).map { LocalDate.parse(it.dateIso) }.toSet()
            entity.toDomain(exclusions)
        } ?: return@withContext null
        if (snapshot.sourceType.isCalendarImport()) {
            val canWriteSystemCalendar = settingsRepository.getCurrent().writeSystemCalendarEnabled && systemCalendarDataSource.hasWritePermission()
            if (!canWriteSystemCalendar || snapshot.systemEventId == null || !systemCalendarDataSource.deleteEvent(snapshot.systemEventId)) {
                return@withContext null
            }
        } else if (snapshot.systemEventId != null && settingsRepository.getCurrent().writeSystemCalendarEnabled && systemCalendarDataSource.hasWritePermission()) {
            // Local-only deletion remains available even when the linked provider event was already removed externally.
            systemCalendarDataSource.deleteEvent(snapshot.systemEventId)
        }
        eventDao.deleteExcludedDatesForEvent(eventId)
        eventDao.deleteEventById(eventId)
        reminderScheduler.cancelForEvent(eventId, listOfNotNull(snapshot.reminderMinute))
        CalendarWidgetProvider.requestUpdate(context)
        snapshot
    }

    override suspend fun deleteOccurrence(eventId: Long, occurrenceDate: LocalDate): CalendarEvent? = withContext(Dispatchers.IO) {
        val current = eventDao.getByIdOnce(eventId) ?: return@withContext null
        val exclusions = eventDao.getExcludedDatesOnce(eventId).map { LocalDate.parse(it.dateIso) }.toMutableSet()
        val domain = current.toDomain(exclusions)
        if (domain.repeatRule == EventRepeatRule.NONE || domain.readOnly) {
            return@withContext deleteEvent(eventId)
        }
        if (!exclusions.add(occurrenceDate)) return@withContext domain
        eventDao.upsertFull(
            current,
            excludedDates = exclusions.map { EventExcludedDateEntity(eventId = eventId, dateIso = it.toString()) },
        )
        CalendarWidgetProvider.requestUpdate(context)
        domain.copy(excludedDates = exclusions)
    }

    override suspend fun restoreEvent(event: CalendarEvent) {
        // A deleted provider event no longer accepts updates, so Undo must create a new one.
        val restored = if (event.sourceType.isCalendarImport()) event.copy(systemEventId = null, readOnly = false) else event
        saveEvent(restored)
    }

    override suspend fun syncSystemEvents(start: LocalDate, end: LocalDate, notifyWidgets: Boolean) = withContext(Dispatchers.IO) {
        val settings = settingsRepository.getCurrent()
        if (!settings.readSystemCalendarEnabled) return@withContext
        val imported = systemCalendarDataSource.loadEvents(start, end)
        val locallyManagedSystemIds = eventDao.getAllOnce()
            .filter { it.sourceType == EventSourceType.LOCAL.name }
            .mapNotNull { it.systemEventId }
            .toSet()
        val writable = settings.writeSystemCalendarEnabled && systemCalendarDataSource.hasWritePermission()
        eventDao.replaceSystemEventsInRange(
            startIso = start.atStartOfDay().toString(),
            endIso = end.atTime(23, 59, 59, 999_999_999).toString(),
            importedEvents = imported
                .filterNot { it.systemEventId in locallyManagedSystemIds }
                .map { event ->
                    event.copy(
                        colorArgb = if (event.sourceType == EventSourceType.THIRD_PARTY_IMPORTED) {
                            settings.thirdPartyCalendarColorArgb
                        } else {
                            settings.systemCalendarColorArgb
                        },
                        readOnly = !writable,
                    ).toEntity()
                },
        )
        if (notifyWidgets) CalendarWidgetProvider.requestUpdate(context)
    }

    override suspend fun setSystemEventsReadOnly(readOnly: Boolean) = withContext(Dispatchers.IO) {
        eventDao.setReadOnlyForSource(EventSourceType.SYSTEM_IMPORTED.name, readOnly)
        eventDao.setReadOnlyForSource(EventSourceType.THIRD_PARTY_IMPORTED.name, readOnly)
        CalendarWidgetProvider.requestUpdate(context)
    }

    override suspend fun syncLocalEventsToSystemCalendar() = withContext(Dispatchers.IO) {
        val settings = settingsRepository.getCurrent()
        if (!settings.writeSystemCalendarEnabled || !systemCalendarDataSource.hasWritePermission()) return@withContext
        eventDao.getAllOnce()
            .filter { it.sourceType == EventSourceType.LOCAL.name && !it.readOnly }
            .forEach { entity ->
                // reminderMinute 现为 events 列，无参 toDomain() 已直接携带（null = 不写任何 alert）。
                systemCalendarDataSource.saveEvent(entity.toDomain())?.let { systemEventId ->
                    eventDao.updateEvent(entity.copy(systemEventId = systemEventId, updatedAtEpochMillis = System.currentTimeMillis()))
                }
            }
        CalendarWidgetProvider.requestUpdate(context)
    }

    override suspend fun getHolidayInfo(start: LocalDate, end: LocalDate): List<HolidayInfo> = withContext(Dispatchers.IO) {
        ensureHolidaySeeded()
        holidayDao.getRange(start.toString(), end.toString()).map { it.toDomain() }
    }

    override suspend fun upsertWidgetConfig(config: WidgetInstanceConfig) = withContext(Dispatchers.IO) {
        widgetConfigDao.upsert(config.toEntity())
        CalendarWidgetProvider.requestUpdate(context)
    }

    override suspend fun getWidgetConfig(widgetId: Int): WidgetInstanceConfig? = withContext(Dispatchers.IO) {
        widgetConfigDao.getById(widgetId)?.toDomain()
    }

    override suspend fun getAllWidgetConfigs(): List<WidgetInstanceConfig> = withContext(Dispatchers.IO) {
        widgetConfigDao.getAll().map { it.toDomain() }
    }

    override suspend fun deleteWidgetConfig(widgetId: Int) = withContext(Dispatchers.IO) {
        widgetConfigDao.delete(widgetId)
    }

    private suspend fun ensureHolidaySeeded() {
        if (holidayDao.count() > 0) return
        val sampleItems = calendarDataAssetProvider.loadSampleHolidayEntities()
        if (sampleItems.isNotEmpty()) {
            holidayDao.upsertAll(sampleItems)
        }
    }

    private fun EventWithRelations.toDomain(): CalendarEvent = event.toDomain(excludedDates.map { LocalDate.parse(it.dateIso) }.toSet())

    private fun EventEntity.toDomain(exclusions: Set<LocalDate> = emptySet()): CalendarEvent {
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
        )
    }

    private fun HolidayInfoEntity.toDomain(): HolidayInfo = HolidayInfo(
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

    private fun CalendarEvent.toEntity(): EventEntity = EventEntity(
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
    )

    private fun WidgetInstanceConfig.toEntity(): cn.sleepystar.mycalendar.data.local.WidgetConfigEntity = cn.sleepystar.mycalendar.data.local.WidgetConfigEntity(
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
    )

    private fun cn.sleepystar.mycalendar.data.local.WidgetConfigEntity.toDomain(): WidgetInstanceConfig = WidgetInstanceConfig(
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
    )
}

private fun EventSourceType.isCalendarImport(): Boolean = this != EventSourceType.LOCAL




