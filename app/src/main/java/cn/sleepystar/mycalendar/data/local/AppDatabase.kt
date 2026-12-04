package cn.sleepystar.mycalendar.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@TypeConverters(RoomConverters::class)
@Database(
    entities = [
        EventEntity::class,
        EventExcludedDateEntity::class,
        HolidayInfoEntity::class,
        WidgetConfigEntity::class,
        HolidaySourceEntity::class,
        HolidayOverrideEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun holidayDao(): HolidayDao
    abstract fun widgetConfigDao(): WidgetConfigDao
}
