package cn.sleepystar.mycalendar.data.repository

import android.content.Context
import cn.sleepystar.mycalendar.data.local.AppDatabase
import cn.sleepystar.mycalendar.data.local.EventEntity
import cn.sleepystar.mycalendar.data.local.EventExcludedDateEntity
import cn.sleepystar.mycalendar.data.local.EventReminderEntity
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
import cn.sleepystar.mycalendar.util.defaultReminderMinutes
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
            val reminders = eventDao.getRemindersOnce(entity.id).map { it.minutesBefore }
            val exclusions = eventDao.getExcludedDatesOnce(entity.id).map { LocalDate.parse(it.dateIso) }.toSet()
            entity.toDomain(reminders, exclusions)
        }
    }

    override suspend fun getAllEvents(): List<CalendarEvent> = withContext(Dispatchers.IO) {
        eventDao.getAllOnce().map { entity ->
            val reminders = eventDao.getRemindersOnce(entity.id).map { it.minutesBefore }
            val exclusions = eventDao.getExcludedDatesOnce(entity.id).map { LocalDate.parse(it.dateIso) }.toSet()
            entity.toDomain(reminders, exclusions)
        }
    }

    override suspend fun seedIfEmpty() = withContext(Dispatchers.IO) {
        if (eventDao.getAllOnce().isNotEmpty()) return@withContext
        val now = LocalDateTime.now()
        val sampleEvents = listOf(
            CalendarEvent(
                id = 0,
                title = "产品评审",
                description = "重点讨论首页月视图、周视图和时间轴。",
                location = "会议室 A-3",
                start = now.withHour(10).withMinute(30).withSecond(0).withNano(0),
                end = now.withHour(12).withMinute(0).withSecond(0).withNano(0),
                allDay = false,
                colorArgb = 0xFF6750A4.toInt(),
                kind = EventKind.NORMAL,
                repeatRule = EventRepeatRule.NONE,
                sourceType = EventSourceType.LOCAL,
                readOnly = false,
                systemEventId = null,
                reminderMinutesBefore = listOf(15),
                excludedDates = emptySet(),
                createdAtEpochMillis = System.currentTimeMillis(),
                updatedAtEpochMillis = System.currentTimeMillis(),
            ),
            CalendarEvent(
                id = 0,
                title = "五一假期",
                description = "法定节假日展示示例。",
                location = null,
                start = LocalDate.of(2026, 5, 1).atStartOfDay(),
                end = LocalDate.of(2026, 5, 3).atTime(23, 59),
                allDay = true,
                colorArgb = 0xFFEF4444.toInt(),
                kind = EventKind.HOLIDAY,
                repeatRule = EventRepeatRule.YEARLY,
                sourceType = EventSourceType.SYSTEM_IMPORTED,
                readOnly = true,
                systemEventId = 1001L,
                reminderMinutesBefore = emptyList(),
                excludedDates = emptySet(),
                createdAtEpochMillis = System.currentTimeMillis(),
                updatedAtEpochMillis = System.currentTimeMillis(),
            ),
            CalendarEvent(
                id = 0,
                title = "跨天发布值守",
                description = "用于演示跨天事件在月视图、周视图和日视图中的显示。",
                location = "机房值班群",
                start = LocalDate.of(2026, 5, 4).atTime(20, 0),
                end = LocalDate.of(2026, 5, 5).atTime(9, 0),
                allDay = false,
                colorArgb = 0xFFF59E0B.toInt(),
                kind = EventKind.NORMAL,
                repeatRule = EventRepeatRule.NONE,
                sourceType = EventSourceType.LOCAL,
                readOnly = false,
                systemEventId = null,
                reminderMinutesBefore = listOf(60),
                excludedDates = emptySet(),
                createdAtEpochMillis = System.currentTimeMillis(),
                updatedAtEpochMillis = System.currentTimeMillis(),
            ),
            CalendarEvent(
                id = 0,
                title = "妈妈生日",
                description = "用于演示生日事件。",
                location = null,
                start = LocalDate.of(2026, 5, 10).atStartOfDay(),
                end = LocalDate.of(2026, 5, 10).atTime(23, 59),
                allDay = true,
                colorArgb = 0xFFEC4899.toInt(),
                kind = EventKind.BIRTHDAY,
                repeatRule = EventRepeatRule.YEARLY,
                sourceType = EventSourceType.LOCAL,
                readOnly = false,
                systemEventId = null,
                reminderMinutesBefore = listOf(0),
                excludedDates = emptySet(),
                createdAtEpochMillis = System.currentTimeMillis(),
                updatedAtEpochMillis = System.currentTimeMillis(),
            ),
        )
        sampleEvents.forEach { saveEvent(it) }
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
        val previousReminderMinutes = if (synchronizedEvent.id != 0L) {
            eventDao.getRemindersOnce(synchronizedEvent.id).map { reminder -> reminder.minutesBefore }
        } else {
            emptyList()
        }
        val entity = synchronizedEvent.toEntity()
        val eventId = eventDao.upsertFull(
            entity,
            reminders = synchronizedEvent.reminderMinutesBefore.map { minutes -> EventReminderEntity(eventId = entity.id, minutesBefore = minutes) },
            excludedDates = synchronizedEvent.excludedDates.map { date -> EventExcludedDateEntity(eventId = entity.id, dateIso = date.toString()) },
        )
        // First cancel removed/changed slots. System-imported events are read-only and never own alarms.
        reminderScheduler.cancelForEvent(eventId, (previousReminderMinutes + synchronizedEvent.reminderMinutesBefore).distinct())
        if (synchronizedEvent.sourceType == EventSourceType.LOCAL && !synchronizedEvent.readOnly && settings.notificationsEnabled) {
            reminderScheduler.scheduleEvent(synchronizedEvent.copy(id = eventId))
        }
        CalendarWidgetProvider.requestUpdate(context)
        eventId
    }

    override suspend fun deleteEvent(eventId: Long): CalendarEvent? = withContext(Dispatchers.IO) {
        val snapshot = eventDao.getByIdOnce(eventId)?.let { entity ->
            val reminders = eventDao.getRemindersOnce(entity.id).map { it.minutesBefore }
            val exclusions = eventDao.getExcludedDatesOnce(entity.id).map { LocalDate.parse(it.dateIso) }.toSet()
            entity.toDomain(reminders, exclusions)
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
        eventDao.deleteRemindersForEvent(eventId)
        eventDao.deleteExcludedDatesForEvent(eventId)
        eventDao.deleteEventById(eventId)
        reminderScheduler.cancelForEvent(eventId, snapshot.reminderMinutesBefore)
        CalendarWidgetProvider.requestUpdate(context)
        snapshot
    }

    override suspend fun deleteOccurrence(eventId: Long, occurrenceDate: LocalDate): CalendarEvent? = withContext(Dispatchers.IO) {
        val current = eventDao.getByIdOnce(eventId) ?: return@withContext null
        val reminders = eventDao.getRemindersOnce(eventId).map { it.minutesBefore }
        val exclusions = eventDao.getExcludedDatesOnce(eventId).map { LocalDate.parse(it.dateIso) }.toMutableSet()
        val domain = current.toDomain(reminders, exclusions)
        if (domain.repeatRule == EventRepeatRule.NONE || domain.readOnly) {
            return@withContext deleteEvent(eventId)
        }
        if (!exclusions.add(occurrenceDate)) return@withContext domain
        eventDao.upsertFull(
            current,
            reminders = eventDao.getRemindersOnce(eventId),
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

    private fun EventWithRelations.toDomain(): CalendarEvent = event.toDomain(reminders.map { it.minutesBefore }, excludedDates.map { LocalDate.parse(it.dateIso) }.toSet())

    private fun EventEntity.toDomain(reminders: List<Int> = emptyList(), exclusions: Set<LocalDate> = emptySet()): CalendarEvent {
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
            reminderMinutesBefore = reminders.ifEmpty { defaultReminderMinutes(runCatching { EventKind.valueOf(kind) }.getOrDefault(EventKind.NORMAL)) },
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




