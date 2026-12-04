package cn.sleepystar.mycalendar.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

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
    // 单个提前提醒分钟数：null = 不提醒，0 = 到点触发。（旧版的 event_reminders 多行表已合并至此列）
    val reminderMinute: Int? = null,
    val remindSystemCalendar: Boolean = true,
    val remindInApp: Boolean = true,
    val remindSystemClock: Boolean = false,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val repeatDay: Int? = null,
    val repeatUntilIso: String? = null,
    val allDayReminderTime: String = "09:00",
    val parentEventId: Long? = null,
    val originalOccurrenceDateIso: String? = null,
    val systemCalendarId: Long? = null,
    val systemRRule: String? = null,
    val systemRDate: String? = null,
    val systemOriginalStartIso: String? = null,
    val syncState: String = "LOCAL_ONLY",
    val syncError: String? = null,
    val syncThroughDateIso: String? = null,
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
    val displayedMonthIso: String? = null,
)

@Entity(tableName = "holiday_sources")
data class HolidaySourceEntity(
    @PrimaryKey val url: String,
    val name: String,
    val importedAt: Long,
    val dayCount: Int,
    val firstDate: String,
    val lastDate: String,
)

@Entity(tableName = "holiday_overrides", primaryKeys = ["sourceUrl", "dateIso"])
data class HolidayOverrideEntity(
    val sourceUrl: String,
    val dateIso: String,
    val name: String,
    val isOffDay: Boolean,
    val importedAt: Long,
)

data class EventWithRelations(
    @Embedded val event: EventEntity,
    @Relation(parentColumn = "id", entityColumn = "eventId") val excludedDates: List<EventExcludedDateEntity>,
)
