package cn.sleepystar.mycalendar.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cn.sleepystar.mycalendar.AppContainer
import cn.sleepystar.mycalendar.MainActivity
import cn.sleepystar.mycalendar.R
import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.util.formatDateTimeForUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime

object NotificationHelper {
    const val CHANNEL_ID = "calendar_reminder_channel"
    private const val CHANNEL_NAME = "日程提醒"
    private const val CHANNEL_DESC = "用于显示日历事件提醒通知"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
            description = CHANNEL_DESC
        }
        manager.createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission")
    fun showReminder(context: Context, event: CalendarEvent, reminderMinutesBefore: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val notificationId = notificationId(event.id, reminderMinutesBefore)
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            MainActivity.createDeepLinkIntent(context, "event/detail/${event.id}?occurrenceDate=${event.start.toLocalDate()}"),
            PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentImmutableFlag(),
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(event.title)
            .setContentText(event.location?.takeIf { it.isNotBlank() } ?: formatDateTimeForUi(event.start, event.allDay))
            .setStyle(NotificationCompat.BigTextStyle().bigText("${event.title} · ${event.sourceLabel}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    private fun notificationId(eventId: Long, minutesBefore: Int): Int = (eventId * 1000L + minutesBefore.toLong()).toInt()
}

class ReminderScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleEvent(event: CalendarEvent) {
        if (event.reminderMinutesBefore.isEmpty()) return
        event.reminderMinutesBefore.forEach { minutes ->
            val trigger = event.start.minusMinutes(minutes.toLong())
            if (trigger.isBefore(LocalDateTime.now())) return@forEach
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                action = ACTION_REMIND
                putExtra(EXTRA_EVENT_ID, event.id)
                putExtra(EXTRA_MINUTES_BEFORE, minutes)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                NotificationHelper.hashCodeFor(event.id, minutes),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentImmutableFlag(),
            )
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                trigger.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
                pendingIntent,
            )
        }
    }

    fun cancelForEvent(eventId: Long, reminderMinutes: List<Int>) {
        for (minutes in reminderMinutes.ifEmpty { defaultReminderSlots() }) {
            val intent = Intent(context, AlarmReceiver::class.java).apply { action = ACTION_REMIND }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                NotificationHelper.hashCodeFor(eventId, minutes),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentImmutableFlag(),
            )
            alarmManager.cancel(pendingIntent)
        }
    }

    fun scheduleResync() {
        context.sendBroadcast(Intent(context, BootCompletedReceiver::class.java))
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
        val minutesBefore = intent.getIntExtra(EXTRA_MINUTES_BEFORE, 0)
        if (eventId <= 0) return
        val app = AppContainer.instance ?: return
        app.applicationScope.launch(Dispatchers.IO) {
            val settings = app.settingsRepository.getCurrent()
            if (!settings.notificationsEnabled || !hasNotificationPermission(context)) return@launch
            val event = app.calendarRepository.getEvent(eventId) ?: return@launch
            if (event.sourceType == EventSourceType.LOCAL && event.canEdit) NotificationHelper.showReminder(context, event, minutesBefore)
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = AppContainer.instance ?: return
        app.applicationScope.launch(Dispatchers.IO) {
            val settings = app.settingsRepository.getCurrent()
            if (!settings.notificationsEnabled || !hasNotificationPermission(context)) return@launch
            app.calendarRepository.getAllEvents().forEach { event ->
                if (event.sourceType == EventSourceType.LOCAL && event.canEdit) app.reminderScheduler.scheduleEvent(event)
            }
        }
    }
}

internal fun hasNotificationPermission(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

internal fun defaultReminderSlots(): List<Int> = listOf(0, 5, 15, 30, 60)
internal fun NotificationHelper.hashCodeFor(eventId: Long, minutesBefore: Int): Int = (eventId * 1000L + minutesBefore.toLong()).toInt()
internal fun pendingIntentImmutableFlag(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

const val ACTION_REMIND = "cn.sleepystar.mycalendar.action.REMIND"
const val EXTRA_EVENT_ID = "extra_event_id"
const val EXTRA_MINUTES_BEFORE = "extra_minutes_before"


