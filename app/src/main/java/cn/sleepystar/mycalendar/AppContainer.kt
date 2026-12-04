package cn.sleepystar.mycalendar

import android.content.Context
import androidx.room.Room
import cn.sleepystar.mycalendar.data.local.AppDatabase
import cn.sleepystar.mycalendar.data.local.MIGRATION_1_2
import cn.sleepystar.mycalendar.data.local.MIGRATION_2_3
import cn.sleepystar.mycalendar.data.local.MIGRATION_3_4
import cn.sleepystar.mycalendar.data.local.MIGRATION_4_5
import cn.sleepystar.mycalendar.data.local.MIGRATION_5_6
import cn.sleepystar.mycalendar.data.local.MIGRATION_6_7
import cn.sleepystar.mycalendar.data.provider.CalendarDataAssetProvider
import cn.sleepystar.mycalendar.data.repository.AppSettingsRepository
import cn.sleepystar.mycalendar.data.repository.CalendarRepository
import cn.sleepystar.mycalendar.data.repository.DefaultCalendarRepository
import cn.sleepystar.mycalendar.reminder.NotificationHelper
import cn.sleepystar.mycalendar.reminder.ReminderScheduler
import cn.sleepystar.mycalendar.system.SystemCalendarDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

object AppContainer {
    var instance: CalendarAppContainer? = null
        private set

    fun init(context: Context) {
        if (instance != null) return
        instance = CalendarAppContainer(context.applicationContext)
    }
}

class CalendarAppContainer(context: Context) {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settingsRepository = AppSettingsRepository(context)
    val database: AppDatabase = Room.databaseBuilder(
        context,
        AppDatabase::class.java,
        "calendar_app.db",
    ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build()
    val systemCalendarDataSource = SystemCalendarDataSource(context)
    val calendarDataAssetProvider = CalendarDataAssetProvider(context)
    val reminderScheduler = ReminderScheduler(context)
    val calendarRepository: CalendarRepository = DefaultCalendarRepository(
        context = context,
        database = database,
        settingsRepository = settingsRepository,
        systemCalendarDataSource = systemCalendarDataSource,
        calendarDataAssetProvider = calendarDataAssetProvider,
        reminderScheduler = reminderScheduler,
    )
    val holidayRepository get() = (calendarRepository as DefaultCalendarRepository).holidays

    init {
        NotificationHelper.ensureChannel(context)
    }
}
