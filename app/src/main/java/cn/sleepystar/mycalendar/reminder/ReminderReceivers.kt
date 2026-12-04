package cn.sleepystar.mycalendar.reminder

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import cn.sleepystar.mycalendar.AppContainer
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.util.occurrenceDates
import cn.sleepystar.mycalendar.util.reminderTrigger
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_EVENT_ID, 0)
        val date = runCatching { LocalDate.parse(intent.getStringExtra("occurrence")) }.getOrNull() ?: return
        AppContainer.init(context)
        val app = AppContainer.instance ?: return
        val pending = goAsync()
        app.applicationScope.launch(Dispatchers.IO) {
            try {
                withTimeout(8_000) {
                    val event = app.calendarRepository.getEvent(id) ?: return@withTimeout
                    val enabled = app.settingsRepository.getCurrent().notificationsEnabled
                    if (enabled && event.sourceType == EventSourceType.LOCAL && event.remindInApp && event.reminderMinute != null &&
                        event.updatedAtEpochMillis == intent.getLongExtra("revision", -1) &&
                        date in occurrenceDates(event, date, date) && reminderTrigger(event, date) <= LocalDateTime.now()) {
                        NotificationHelper.showReminder(context, event, date)
                    }
                    if (enabled && event.sourceType == EventSourceType.LOCAL) app.reminderScheduler.scheduleEvent(event)
                }
            } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                app.reminderScheduler.scheduleResync()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                app.reminderScheduler.scheduleResync()
            } finally { pending.finish() }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
                android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)) return
        ReminderScheduler(context).scheduleResync()
    }
}

class ReminderResyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        AppContainer.init(applicationContext)
        val app = AppContainer.instance ?: return Result.retry()
        app.calendarRepository.refreshLunarExports()
        val enabled = app.settingsRepository.getCurrent().notificationsEnabled
        app.calendarRepository.getAllEvents().filter { it.sourceType == EventSourceType.LOCAL }.forEach {
            if (enabled) app.reminderScheduler.scheduleEvent(it)
            else app.reminderScheduler.cancelForEvent(it.id, listOfNotNull(it.reminderMinute))
        }
        return Result.success()
    }
}
