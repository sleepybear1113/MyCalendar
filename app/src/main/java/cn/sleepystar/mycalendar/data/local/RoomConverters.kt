package cn.sleepystar.mycalendar.data.local

import androidx.room.TypeConverter
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.data.model.HolidayType
import cn.sleepystar.mycalendar.data.model.WidgetClickBehavior
import cn.sleepystar.mycalendar.data.model.WidgetViewMode
import java.time.LocalDate
import java.time.LocalDateTime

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
