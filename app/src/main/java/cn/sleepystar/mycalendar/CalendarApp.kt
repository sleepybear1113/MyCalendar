package cn.sleepystar.mycalendar

import android.app.Application
import kotlinx.coroutines.launch

class CalendarApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContainer.init(this)
        val app = AppContainer.instance ?: return
        app.reminderScheduler.scheduleResync()
        app.applicationScope.launch {
            app.calendarRepository.seedIfEmpty()
        }
    }
}
