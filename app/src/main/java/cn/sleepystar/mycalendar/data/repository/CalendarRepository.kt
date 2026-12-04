package cn.sleepystar.mycalendar.data.repository

import android.content.Context
import android.content.ComponentName
import android.appwidget.AppWidgetManager
import cn.sleepystar.mycalendar.data.local.AppDatabase
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.data.provider.CalendarDataAssetProvider
import cn.sleepystar.mycalendar.reminder.ReminderScheduler
import cn.sleepystar.mycalendar.system.SystemCalendarDataSource
import cn.sleepystar.mycalendar.widget.CalendarWidgetProvider
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

data class SaveOutcome(val eventId: Long, val warning: String? = null)
data class DeleteReceipt(val snapshots: List<CalendarEvent>, val removedIds: Set<Long>, val warning: String? = null)

interface CalendarRepository {
    val eventsFlow: Flow<List<CalendarEvent>>
    val syncMessage: kotlinx.coroutines.flow.StateFlow<String?>
    suspend fun getEvent(eventId: Long): CalendarEvent?
    suspend fun getAllEvents(): List<CalendarEvent>
    suspend fun seedIfEmpty()
    suspend fun saveEvent(event: CalendarEvent): Long
    suspend fun saveChange(event: CalendarEvent, scope: EventChangeScope, occurrence: LocalDate?): SaveOutcome
    suspend fun deleteChange(eventId: Long, scope: EventChangeScope, occurrence: LocalDate?): DeleteReceipt
    suspend fun undoDelete(receipt: DeleteReceipt)
    suspend fun syncSystemEvents(start: LocalDate, end: LocalDate, notifyWidgets: Boolean = true)
    suspend fun setSystemEventsReadOnly(readOnly: Boolean)
    suspend fun syncLocalEventsToSystemCalendar()
    suspend fun refreshLunarExports()
    suspend fun getHolidayInfo(start: LocalDate, end: LocalDate): List<HolidayInfo>
    suspend fun upsertWidgetConfig(config: WidgetInstanceConfig, notifyWidgets: Boolean = true)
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
    private val events = EventRepository(context, database, settingsRepository, systemCalendarDataSource, reminderScheduler)
    val holidays = HolidayRepository(context, database)
    override val eventsFlow get() = events.eventsFlow
    override val syncMessage get() = events.syncMessage
    override suspend fun getEvent(eventId: Long) = events.getEvent(eventId)
    override suspend fun getAllEvents() = events.getAllEvents()
    override suspend fun saveEvent(event: CalendarEvent) = saveChange(event, EventChangeScope.ALL, null).eventId
    override suspend fun saveChange(event: CalendarEvent, scope: EventChangeScope, occurrence: LocalDate?) = events.saveChange(event, scope, occurrence)
    override suspend fun deleteChange(eventId: Long, scope: EventChangeScope, occurrence: LocalDate?) = events.deleteChange(eventId, scope, occurrence)
    override suspend fun undoDelete(receipt: DeleteReceipt) = events.undoDelete(receipt)
    override suspend fun syncSystemEvents(start: LocalDate, end: LocalDate, notifyWidgets: Boolean) = events.syncSystemEvents(start, end, notifyWidgets)
    override suspend fun syncLocalEventsToSystemCalendar() = events.syncLocalEvents()
    override suspend fun refreshLunarExports() = events.refreshLunarExports()
    override suspend fun setSystemEventsReadOnly(readOnly: Boolean) {
        // Per-calendar access is re-evaluated during queries, never overwritten with a global flag.
        events.updateWriteAccess(readOnly)
    }
    override suspend fun seedIfEmpty() { /* Demo holiday assets are fixtures, not production holiday data. */ }
    override suspend fun getHolidayInfo(start: LocalDate, end: LocalDate) = holidays.getRange(start, end)
    override suspend fun upsertWidgetConfig(config: WidgetInstanceConfig, notifyWidgets: Boolean) = withContext(Dispatchers.IO) {
        require(config.widgetId > 0) { "请从桌面添加或配置实际的小组件" }
        database.widgetConfigDao().upsert(config.toEntity())
        if (notifyWidgets) CalendarWidgetProvider.requestUpdate(context)
    }
    override suspend fun getWidgetConfig(widgetId: Int) = withContext(Dispatchers.IO) { database.widgetConfigDao().getById(widgetId)?.toDomain() }
    override suspend fun getAllWidgetConfigs() = withContext(Dispatchers.IO) {
        val activeIds = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java)).toSet()
        database.widgetConfigDao().getAll().filter { it.widgetId in activeIds }.map { it.toDomain() }
    }
    override suspend fun deleteWidgetConfig(widgetId: Int) = withContext(Dispatchers.IO) { database.widgetConfigDao().delete(widgetId) }
}
