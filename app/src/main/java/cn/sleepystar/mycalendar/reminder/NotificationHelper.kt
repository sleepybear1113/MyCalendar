package cn.sleepystar.mycalendar.reminder

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.Manifest
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.MainActivity
import cn.sleepystar.mycalendar.R
import java.time.LocalDate

object NotificationHelper {
    const val CHANNEL_ID = "calendar_reminder_channel"
    fun ensureChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "日程提醒", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "日历事件提醒" }
        ) // Never delete/recreate a channel: its sound and importance belong to the user.
    }

    @SuppressLint("MissingPermission")
    fun showReminder(context: Context, event: CalendarEvent, occurrence: LocalDate) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val tag = "event/${event.id}/$occurrence"
        val intent = MainActivity.createDeepLinkIntent(context, "event/detail/${event.id}?occurrenceDate=$occurrence", identity = tag)
        val pending = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher).setContentTitle(event.title)
            .setContentText("$occurrence · ${if (event.allDay) "全天" else event.start.toLocalTime()}${event.location?.let { " · $it" }.orEmpty()}")
            .setAutoCancel(true).setContentIntent(pending).build()
        NotificationManagerCompat.from(context).notify(tag, 0, notification)
    }
}

internal fun hasNotificationPermission(context: Context): Boolean =
    (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()
