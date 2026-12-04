package cn.sleepystar.mycalendar.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.datastore.preferences.core.edit
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.util.nextReminder
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < 31 || alarmManager.canScheduleExactAlarms()

    fun scheduleEvent(event: CalendarEvent) {
        cancelForEvent(event.id, listOfNotNull(event.reminderMinute))
        if (!hasNotificationPermission(context)) return
        val next = nextReminder(event, LocalDateTime.now()) ?: return
        val pending = PendingIntent.getBroadcast(context, 0, alarmIntent(event.id).apply {
            putExtra(EXTRA_EVENT_ID, event.id)
            putExtra("occurrence", next.occurrenceDate.toString())
            putExtra("revision", event.updatedAtEpochMillis)
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val time = next.trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        try {
            if (canScheduleExact()) alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
            else alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
        } catch (_: SecurityException) {
            // Permission can be revoked between checking and scheduling.
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
        }
    }

    fun cancelForEvent(eventId: Long, reminderMinutes: List<Int> = emptyList()) {
        PendingIntent.getBroadcast(context, 0, alarmIntent(eventId), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
            alarmManager.cancel(it); it.cancel()
        }
        // Retire alarms created by schema <= 6 during migration/edit/delete.
        reminderMinutes.forEach { minutes ->
            PendingIntent.getBroadcast(context, (eventId * 1000 + minutes).toInt(),
                Intent(context, AlarmReceiver::class.java).setAction(ACTION_REMIND),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let { alarmManager.cancel(it); it.cancel() }
        }
    }

    fun scheduleResync() {
        WorkManager.getInstance(context).enqueueUniqueWork("rebuild-reminders", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ReminderResyncWorker>().build())
    }

    private fun alarmIntent(eventId: Long) = Intent(context, AlarmReceiver::class.java)
        .setAction(ACTION_REMIND).setData(Uri.parse("mycalendar://reminders/$eventId"))
}

const val ACTION_REMIND = "cn.sleepystar.mycalendar.action.REMIND"
const val EXTRA_EVENT_ID = "extra_event_id"
