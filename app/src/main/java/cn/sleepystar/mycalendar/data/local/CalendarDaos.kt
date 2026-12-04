package cn.sleepystar.mycalendar.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import cn.sleepystar.mycalendar.data.model.EventSourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Dao
interface EventDao {
    @Query("SELECT * FROM events WHERE parentEventId = :parentId AND sourceType = 'LOCAL'")
    suspend fun getChildren(parentId: Long): List<EventEntity>

    @Query("DELETE FROM events WHERE (systemEventId = :providerId OR parentEventId = :providerId) AND sourceType != 'LOCAL'")
    suspend fun clearImportedSeries(providerId: Long)
    @Transaction
    @Query("SELECT * FROM events ORDER BY startIso ASC, updatedAtEpochMillis DESC")
    fun observeAll(): Flow<List<EventWithRelations>>

    @Transaction
    @Query("SELECT * FROM events WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<EventWithRelations?>

    @Query("SELECT * FROM events ORDER BY startIso ASC, updatedAtEpochMillis DESC")
    suspend fun getAllOnce(): List<EventEntity>

    @Transaction
    @Query("SELECT * FROM events ORDER BY startIso ASC, updatedAtEpochMillis DESC")
    suspend fun getAllWithRelations(): List<EventWithRelations>

    @Query("SELECT * FROM events WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: Long): EventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(entity: EventEntity): Long

    @Update
    suspend fun updateEvent(entity: EventEntity)

    @Delete
    suspend fun deleteEvent(entity: EventEntity)

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun deleteEventById(id: Long)

    @Query("SELECT * FROM events WHERE sourceType = :sourceType AND startIso < :endIso AND endIso > :startIso")
    suspend fun getEventsOverlappingRange(sourceType: String, startIso: String, endIso: String): List<EventEntity>

    @Query("UPDATE events SET readOnly = :readOnly WHERE sourceType = :sourceType")
    suspend fun setReadOnlyForSource(sourceType: String, readOnly: Boolean)

    @Query("DELETE FROM event_excluded_dates WHERE eventId = :eventId")
    suspend fun deleteExcludedDatesForEvent(eventId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExcludedDates(items: List<EventExcludedDateEntity>)

    @Query("SELECT * FROM event_excluded_dates WHERE eventId = :eventId ORDER BY dateIso ASC")
    suspend fun getExcludedDatesOnce(eventId: Long): List<EventExcludedDateEntity>

    @Transaction
    suspend fun upsertFull(
        event: EventEntity,
        excludedDates: List<EventExcludedDateEntity>,
    ): Long {
        val eventId = when {
            event.id == 0L -> insertEvent(event)
            getByIdOnce(event.id) == null -> insertEvent(event)
            else -> {
                updateEvent(event)
                event.id
            }
        }
        deleteExcludedDatesForEvent(eventId)
        if (excludedDates.isNotEmpty()) insertExcludedDates(excludedDates.map { it.copy(eventId = eventId) })
        return eventId
    }

    @Transaction
    suspend fun replaceSystemEventsInRange(
        startIso: String,
        endIso: String,
        importedEvents: List<EventEntity>,
    ): Boolean {
        val existing = (getEventsOverlappingRange(EventSourceType.SYSTEM_IMPORTED.name, startIso, endIso) +
            getEventsOverlappingRange(EventSourceType.THIRD_PARTY_IMPORTED.name, startIso, endIso)).associateBy { it.id }
        val incoming = importedEvents.associateBy { it.id }
        val removed = existing.values.filter { it.id !in incoming }
        val changed = importedEvents.filter { existing[it.id] != it }
        removed.forEach { event ->
            deleteExcludedDatesForEvent(event.id)
            deleteEventById(event.id)
        }
        changed.forEach { event ->
            if (event.id in existing) updateEvent(event) else insertEvent(event)
        }
        // A no-op sync must not invalidate Room observers or trigger a widget redraw.
        return removed.isNotEmpty() || changed.isNotEmpty()
    }
}

@Dao
interface HolidayDao {
    @Query("SELECT * FROM holiday_sources ORDER BY importedAt DESC")
    fun observeSources(): Flow<List<HolidaySourceEntity>>

    @Query("SELECT * FROM holiday_overrides WHERE dateIso BETWEEN :start AND :end ORDER BY importedAt ASC, sourceUrl ASC")
    suspend fun getOverrides(start: String, end: String): List<HolidayOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: HolidaySourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOverrides(items: List<HolidayOverrideEntity>)

    @Query("DELETE FROM holiday_overrides WHERE sourceUrl = :url")
    suspend fun deleteOverrides(url: String)

    @Query("DELETE FROM holiday_sources WHERE url = :url")
    suspend fun deleteSourceRecord(url: String)

    @Transaction
    suspend fun replaceSource(source: HolidaySourceEntity, days: List<HolidayOverrideEntity>) {
        deleteOverrides(source.url)
        upsertSource(source)
        upsertOverrides(days)
    }

    @Transaction
    suspend fun deleteSource(url: String) {
        deleteOverrides(url)
        deleteSourceRecord(url)
    }
    @Query("SELECT COUNT(*) FROM holiday_info")
    suspend fun count(): Int

    @Query("SELECT * FROM holiday_info WHERE dateIso BETWEEN :startIso AND :endIso ORDER BY dateIso ASC")
    suspend fun getRange(startIso: String, endIso: String): List<HolidayInfoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<HolidayInfoEntity>)

    @Query("DELETE FROM holiday_info")
    suspend fun clearAll()
}

@Dao
interface WidgetConfigDao {
    @Query("SELECT * FROM widget_configs WHERE widgetId = :widgetId LIMIT 1")
    suspend fun getById(widgetId: Int): WidgetConfigEntity?

    @Query("SELECT * FROM widget_configs")
    suspend fun getAll(): List<WidgetConfigEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WidgetConfigEntity)

    @Query("DELETE FROM widget_configs WHERE widgetId = :widgetId")
    suspend fun delete(widgetId: Int)
}
