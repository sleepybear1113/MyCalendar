package cn.sleepystar.mycalendar.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.data.model.HolidayType
import cn.sleepystar.mycalendar.data.model.WidgetClickBehavior
import cn.sleepystar.mycalendar.data.model.WidgetViewMode
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalDateTime

@Entity(tableName = "events", indices = [Index("startIso"), Index("endIso"), Index("sourceType"), Index("systemEventId")])
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String,
    val location: String?,
    val startIso: String,
    val endIso: String,
    val allDay: Boolean,
    val colorArgb: Int,
    val kind: String,
    val repeatRule: String,
    val sourceType: String,
    val readOnly: Boolean,
    val systemEventId: Long?,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)

@Entity(tableName = "event_reminders", indices = [Index("eventId")])
data class EventReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventId: Long,
    val minutesBefore: Int,
    val method: String = "notification",
)

@Entity(tableName = "event_excluded_dates", indices = [Index("eventId"), Index(value = ["eventId", "dateIso"], unique = true)])
data class EventExcludedDateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventId: Long,
    val dateIso: String,
)

@Entity(tableName = "holiday_info")
data class HolidayInfoEntity(
    @PrimaryKey val dateIso: String,
    val lunarText: String,
    val festivalText: String?,
    val traditionalFestivalText: String? = null,
    val gregorianFestivalText: String? = null,
    val solarTermText: String?,
    val holidayType: String,
    val holidayLabel: String?,
    val holidayName: String?,
    val workdayOverride: Boolean,
    val source: String,
)

@Entity(tableName = "widget_configs")
data class WidgetConfigEntity(
    @PrimaryKey val widgetId: Int,
    val viewMode: String,
    val sizePreset: String,
    val transparency: Int,
    val showLunar: Boolean,
    val showHoliday: Boolean,
    val showWeekNumber: Boolean,
    val clickBehavior: String,
    val targetDateIso: String?,
    val accentColorArgb: Int,
    val fontScale: Float = 1f,
    val dateFontScale: Float = 1f,
    val updatedAtEpochMillis: Long,
)

data class EventWithRelations(
    @Embedded val event: EventEntity,
    @Relation(parentColumn = "id", entityColumn = "eventId") val reminders: List<EventReminderEntity>,
    @Relation(parentColumn = "id", entityColumn = "eventId") val excludedDates: List<EventExcludedDateEntity>,
)

@Dao
interface EventDao {
    @Transaction
    @Query("SELECT * FROM events ORDER BY startIso ASC, updatedAtEpochMillis DESC")
    fun observeAll(): Flow<List<EventWithRelations>>

    @Transaction
    @Query("SELECT * FROM events WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<EventWithRelations?>

    @Query("SELECT * FROM events ORDER BY startIso ASC, updatedAtEpochMillis DESC")
    suspend fun getAllOnce(): List<EventEntity>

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

    @Query("SELECT * FROM events WHERE sourceType = :sourceType AND startIso <= :endIso AND endIso >= :startIso")
    suspend fun getEventsOverlappingRange(sourceType: String, startIso: String, endIso: String): List<EventEntity>

    @Query("UPDATE events SET readOnly = :readOnly WHERE sourceType = :sourceType")
    suspend fun setReadOnlyForSource(sourceType: String, readOnly: Boolean)

    @Query("DELETE FROM event_reminders WHERE eventId = :eventId")
    suspend fun deleteRemindersForEvent(eventId: Long)

    @Query("DELETE FROM event_excluded_dates WHERE eventId = :eventId")
    suspend fun deleteExcludedDatesForEvent(eventId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminders(items: List<EventReminderEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExcludedDates(items: List<EventExcludedDateEntity>)

    @Query("SELECT * FROM event_reminders WHERE eventId = :eventId ORDER BY minutesBefore ASC")
    suspend fun getRemindersOnce(eventId: Long): List<EventReminderEntity>

    @Query("SELECT * FROM event_excluded_dates WHERE eventId = :eventId ORDER BY dateIso ASC")
    suspend fun getExcludedDatesOnce(eventId: Long): List<EventExcludedDateEntity>

    @Transaction
    suspend fun upsertFull(
        event: EventEntity,
        reminders: List<EventReminderEntity>,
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
        deleteRemindersForEvent(eventId)
        deleteExcludedDatesForEvent(eventId)
        if (reminders.isNotEmpty()) insertReminders(reminders.map { it.copy(eventId = eventId) })
        if (excludedDates.isNotEmpty()) insertExcludedDates(excludedDates.map { it.copy(eventId = eventId) })
        return eventId
    }

    @Transaction
    suspend fun replaceSystemEventsInRange(
        startIso: String,
        endIso: String,
        importedEvents: List<EventEntity>,
    ) {
        (getEventsOverlappingRange(EventSourceType.SYSTEM_IMPORTED.name, startIso, endIso) +
            getEventsOverlappingRange(EventSourceType.THIRD_PARTY_IMPORTED.name, startIso, endIso)).forEach { event ->
            deleteRemindersForEvent(event.id)
            deleteExcludedDatesForEvent(event.id)
            deleteEventById(event.id)
        }
        importedEvents.forEach { event -> insertEvent(event) }
    }
}

@Dao
interface HolidayDao {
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

@TypeConverters(RoomConverters::class)
@Database(
    entities = [
        EventEntity::class,
        EventReminderEntity::class,
        EventExcludedDateEntity::class,
        HolidayInfoEntity::class,
        WidgetConfigEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun holidayDao(): HolidayDao
    abstract fun widgetConfigDao(): WidgetConfigDao
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE widget_configs ADD COLUMN fontScale REAL NOT NULL DEFAULT 1.0")
        database.execSQL("ALTER TABLE widget_configs ADD COLUMN dateFontScale REAL NOT NULL DEFAULT 1.0")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE holiday_info ADD COLUMN traditionalFestivalText TEXT")
        database.execSQL("ALTER TABLE holiday_info ADD COLUMN gregorianFestivalText TEXT")
    }
}

class RoomConverters {
    @TypeConverter fun fromEventKind(value: EventKind): String = value.name
    @TypeConverter fun toEventKind(value: String): EventKind = runCatching { EventKind.valueOf(value) }.getOrDefault(EventKind.NORMAL)

    @TypeConverter fun fromRepeatRule(value: EventRepeatRule): String = value.name
    @TypeConverter fun toRepeatRule(value: String): EventRepeatRule = runCatching { EventRepeatRule.valueOf(value) }.getOrDefault(EventRepeatRule.NONE)

    @TypeConverter fun fromSourceType(value: EventSourceType): String = value.name
    @TypeConverter fun toSourceType(value: String): EventSourceType = runCatching { EventSourceType.valueOf(value) }.getOrDefault(EventSourceType.LOCAL)

    @TypeConverter fun fromHolidayType(value: HolidayType): String = value.name
    @TypeConverter fun toHolidayType(value: String): HolidayType = runCatching { HolidayType.valueOf(value) }.getOrDefault(HolidayType.NONE)

    @TypeConverter fun fromWidgetViewMode(value: WidgetViewMode): String = value.name
    @TypeConverter fun toWidgetViewMode(value: String): WidgetViewMode = runCatching { WidgetViewMode.valueOf(value) }.getOrDefault(WidgetViewMode.MONTH)

    @TypeConverter fun fromWidgetClickBehavior(value: WidgetClickBehavior): String = value.name
    @TypeConverter fun toWidgetClickBehavior(value: String): WidgetClickBehavior = runCatching { WidgetClickBehavior.valueOf(value) }.getOrDefault(WidgetClickBehavior.HOME)

    @TypeConverter fun fromLocalDate(value: LocalDate?): String? = value?.toString()
    @TypeConverter fun toLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter fun fromLocalDateTime(value: LocalDateTime?): String? = value?.toString()
    @TypeConverter fun toLocalDateTime(value: String?): LocalDateTime? = value?.let(LocalDateTime::parse)
}

