package cn.sleepystar.mycalendar.data.repository

import android.content.Context
import androidx.room.withTransaction
import cn.sleepystar.mycalendar.data.local.AppDatabase
import cn.sleepystar.mycalendar.data.local.EventExcludedDateEntity
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.reminder.ReminderScheduler
import cn.sleepystar.mycalendar.system.changeImported
import cn.sleepystar.mycalendar.system.SystemCalendarDataSource
import cn.sleepystar.mycalendar.util.isLunar
import cn.sleepystar.mycalendar.widget.CalendarWidgetProvider
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Owns event mutations, local transactions and the boundary to the external calendar provider. */
internal class EventRepository(
    private val context: Context, private val db: AppDatabase, private val settings: AppSettingsRepository,
    private val provider: SystemCalendarDataSource, private val alarms: ReminderScheduler,
) {
    private val dao = db.eventDao()
    private val mutex = Mutex()
    val eventsFlow = dao.observeAll().map { list -> list.map { it.toDomain() } }
        .distinctUntilChanged().flowOn(Dispatchers.Default)
    val syncMessage = MutableStateFlow<String?>(null)

    suspend fun getEvent(id: Long): CalendarEvent? = withContext(Dispatchers.IO) {
        dao.getByIdOnce(id)?.toDomain(dao.getExcludedDatesOnce(id).map { LocalDate.parse(it.dateIso) }.toSet())
    }
    suspend fun getAllEvents(): List<CalendarEvent> = withContext(Dispatchers.IO) { dao.getAllWithRelations().map { it.toDomain() } }

    private suspend fun persist(event: CalendarEvent): CalendarEvent {
        val id = dao.upsertFull(event.toEntity(), event.excludedDates.map { EventExcludedDateEntity(eventId = event.id, dateIso = it.toString()) })
        return event.copy(id = id)
    }

    suspend fun saveChange(draft: CalendarEvent, scope: EventChangeScope, occurrence: LocalDate?): SaveOutcome = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(draft.title.isNotBlank() && draft.end > draft.start) { "标题和事件时间不合法" }
            require(draft.reminderMinute == null || draft.reminderMinute in 0..5_256_000) { "提醒提前时间须在 0 至 10 年之间" }
            val original = if (draft.id != 0L) getEvent(draft.id) ?: error("事件已被删除，请返回刷新") else null
            if (original != null && original.sourceType != EventSourceType.LOCAL) {
                check(settings.getCurrent().writeSystemCalendarEnabled) { "请先开启系统日历写入" }
                val providerId = provider.changeImported(original, draft, scope).getOrThrow()
                dao.clearImportedSeries(original.parentEventId ?: requireNotNull(original.systemEventId))
                syncSystemEventsUnlocked(minOf(original.start.toLocalDate(), draft.start.toLocalDate()).minusDays(7), maxOf(original.end.toLocalDate(), draft.end.toLocalDate()).plusDays(7))
                val saved = getAllEvents().filter { it.systemEventId == providerId }.minByOrNull { kotlin.math.abs(java.time.Duration.between(it.start, draft.start).seconds) }
                CalendarWidgetProvider.requestUpdate(context)
                return@withLock SaveOutcome(saved?.id ?: original.id, syncMessage.value)
            }
            val effectiveScope = if (original?.isRepeating == true && occurrence != null) scope else EventChangeScope.ALL
            var changed = draft.copy(updatedAtEpochMillis = System.currentTimeMillis(), remindSystemClock = false)
            val touched = mutableListOf<CalendarEvent>()
            db.withTransaction {
                if (effectiveScope == EventChangeScope.THIS_OCCURRENCE && original != null && occurrence != null) {
                    touched += persist(original.copy(excludedDates = original.excludedDates + occurrence, updatedAtEpochMillis = System.currentTimeMillis()))
                    changed = changed.copy(id = 0, repeatRule = EventRepeatRule.NONE, repeatUntil = null, excludedDates = emptySet(),
                        parentEventId = original.id, originalOccurrenceDate = occurrence, systemEventId = null, systemRRule = null, systemRDate = null)
                } else if (effectiveScope == EventChangeScope.THIS_AND_FOLLOWING && original != null && occurrence != null && occurrence > original.start.toLocalDate()) {
                    touched += persist(original.copy(repeatUntil = occurrence.minusDays(1), updatedAtEpochMillis = System.currentTimeMillis()))
                    changed = changed.copy(id = 0, systemEventId = null, excludedDates = original.excludedDates.filter { it >= occurrence }.toSet())
                }
                changed = persist(changed)
                if (effectiveScope == EventChangeScope.THIS_AND_FOLLOWING && original != null && changed.id != original.id) {
                    dao.getChildren(original.id).forEach { child ->
                        if (child.originalOccurrenceDateIso.orEmpty() >= occurrence.toString()) {
                            dao.updateEvent(child.copy(parentEventId = changed.id))
                        }
                    }
                }
                touched += changed
            }
            val messages = touched.mapNotNull { synchronizeAndSchedule(it).syncError }.distinct()
            CalendarWidgetProvider.requestUpdate(context)
            SaveOutcome(changed.id, messages.takeIf { it.isNotEmpty() }?.joinToString("；")?.let { "已保存到本地；系统同步未完成：$it" })
        }
    }

    private suspend fun synchronizeAndSchedule(event: CalendarEvent): CalendarEvent {
        val config = settings.getCurrent()
        var result = event
        if (config.writeSystemCalendarEnabled) {
            val calendarId = event.systemCalendarId ?: config.selectedSystemCalendarId
            val response = provider.saveEvent(event, calendarId)
            result = response.fold(
                { event.copy(systemEventId = it, systemCalendarId = calendarId, syncState = EventSyncState.SYNCED, syncError = null,
                    syncThroughDate = if (event.repeatRule.isLunar()) maxOf(event.start.toLocalDate(), LocalDate.now()).plusYears(5) else null) },
                { event.copy(syncState = EventSyncState.FAILED, syncError = it.message ?: "系统日历写入失败") },
            )
        } else result = event.copy(syncState = if (event.systemEventId == null) EventSyncState.LOCAL_ONLY else EventSyncState.PENDING,
            syncError = if (event.systemEventId == null) null else "系统写入已关闭，待重新开启后同步")
        persist(result)
        alarms.cancelForEvent(event.id, listOfNotNull(event.reminderMinute))
        if (config.notificationsEnabled) alarms.scheduleEvent(result)
        return result
    }

    suspend fun deleteChange(id: Long, scope: EventChangeScope, occurrence: LocalDate?): DeleteReceipt = withContext(Dispatchers.IO) {
        mutex.withLock {
            val original = getEvent(id) ?: error("事件已不存在")
            if (original.sourceType != EventSourceType.LOCAL) {
                check(settings.getCurrent().writeSystemCalendarEnabled) { "请先开启系统日历写入" }
                provider.changeImported(original, null, scope).getOrThrow()
                dao.clearImportedSeries(original.parentEventId ?: requireNotNull(original.systemEventId))
                syncSystemEventsUnlocked(original.start.toLocalDate().minusDays(7), original.end.toLocalDate().plusDays(7))
                CalendarWidgetProvider.requestUpdate(context)
                return@withLock DeleteReceipt(emptyList(), emptySet()) // Provider undo requires preserving external exceptions; don't offer a false undo.
            }
            val children = dao.getChildren(id).mapNotNull { getEvent(it.id) }
            val deleteAll = !original.isRepeating || scope == EventChangeScope.ALL || occurrence == null ||
                (scope == EventChangeScope.THIS_AND_FOLLOWING && occurrence <= original.start.toLocalDate())
            val removed = if (deleteAll) listOf(original) + children else if (scope == EventChangeScope.THIS_AND_FOLLOWING)
                children.filter { (it.originalOccurrenceDate ?: it.start.toLocalDate()) >= requireNotNull(occurrence) } else emptyList()
            // Linked deletions must complete remotely before dropping their only local references.
            val linkedIds = removed.mapNotNull { it.systemEventId }
            if (linkedIds.isNotEmpty()) {
                check(settings.getCurrent().writeSystemCalendarEnabled) { "此事件已同步，请开启系统日历写入后删除，以免系统副本遗留" }
                provider.deleteEvents(linkedIds).getOrThrow()
            }
            var remaining: CalendarEvent? = null
            db.withTransaction {
                if (!deleteAll) remaining = persist(if (scope == EventChangeScope.THIS_OCCURRENCE)
                    original.copy(excludedDates = original.excludedDates + requireNotNull(occurrence), updatedAtEpochMillis = System.currentTimeMillis())
                else original.copy(repeatUntil = requireNotNull(occurrence).minusDays(1), updatedAtEpochMillis = System.currentTimeMillis()))
                removed.forEach { dao.deleteExcludedDatesForEvent(it.id); dao.deleteEventById(it.id) }
            }
            removed.forEach { alarms.cancelForEvent(it.id, listOfNotNull(it.reminderMinute)) }
            val warning = remaining?.let { synchronizeAndSchedule(it).syncError }
            CalendarWidgetProvider.requestUpdate(context)
            DeleteReceipt(listOf(original) + removed.filter { it.id != original.id }, removed.map { it.id }.toSet(),
                warning?.let { "本地已删除，系统副本尚未更新：$it" })
        }
    }

    suspend fun undoDelete(receipt: DeleteReceipt) = withContext(Dispatchers.IO) {
        mutex.withLock {
            receipt.snapshots.forEach {
                val restored = persist(it.copy(systemEventId = if (it.id in receipt.removedIds) null else it.systemEventId,
                    updatedAtEpochMillis = System.currentTimeMillis()))
                synchronizeAndSchedule(restored)
            }
            CalendarWidgetProvider.requestUpdate(context)
        }
    }

    suspend fun syncSystemEvents(start: LocalDate, end: LocalDate, notifyWidgets: Boolean = true) = withContext(Dispatchers.IO) {
        mutex.withLock { syncSystemEventsUnlocked(start, end, notifyWidgets) }
    }

    private suspend fun syncSystemEventsUnlocked(start: LocalDate, end: LocalDate, notifyWidgets: Boolean = true) {
        val config = settings.getCurrent()
        if (!config.readSystemCalendarEnabled) return
        provider.loadEvents(start, end).fold(onSuccess = { imported ->
            val managedIds = dao.getAllOnce().filter { it.sourceType == EventSourceType.LOCAL.name }.mapNotNull { it.systemEventId }.toSet()
            val changed = dao.replaceSystemEventsInRange(start.atStartOfDay().toString(), end.plusDays(1).atStartOfDay().toString(),
                imported.filterNot { it.systemEventId in managedIds }.map {
                    it.copy(readOnly = it.readOnly || !config.writeSystemCalendarEnabled || !provider.hasWritePermission(),
                        colorArgb = if (it.sourceType == EventSourceType.THIRD_PARTY_IMPORTED) config.thirdPartyCalendarColorArgb else config.systemCalendarColorArgb).toEntity()
                })
            syncMessage.value = null
            if (notifyWidgets && changed) CalendarWidgetProvider.requestUpdate(context)
        }, onFailure = { syncMessage.value = it.message ?: "读取系统日历失败，已保留上次缓存" })
    }

    suspend fun syncLocalEvents() = withContext(Dispatchers.IO) {
        mutex.withLock {
            getAllEvents().filter { it.sourceType == EventSourceType.LOCAL }.forEach { synchronizeAndSchedule(it) }
            CalendarWidgetProvider.requestUpdate(context)
        }
    }

    suspend fun refreshLunarExports() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (settings.getCurrent().writeSystemCalendarEnabled) getAllEvents().filter {
                it.sourceType == EventSourceType.LOCAL && it.repeatRule.isLunar() && it.systemEventId != null &&
                    (it.syncThroughDate == null || it.syncThroughDate < LocalDate.now().plusYears(1))
            }.forEach { synchronizeAndSchedule(it) }
        }
    }

    suspend fun updateWriteAccess(readOnly: Boolean) = withContext(Dispatchers.IO) {
        if (readOnly) {
            dao.setReadOnlyForSource(EventSourceType.SYSTEM_IMPORTED.name, true)
            dao.setReadOnlyForSource(EventSourceType.THIRD_PARTY_IMPORTED.name, true)
        } else {
            val imported = getAllEvents().filter { it.sourceType != EventSourceType.LOCAL }
            if (imported.isNotEmpty()) syncSystemEvents(imported.minOf { it.start.toLocalDate() }, imported.maxOf { it.end.toLocalDate() })
        }
    }
}
