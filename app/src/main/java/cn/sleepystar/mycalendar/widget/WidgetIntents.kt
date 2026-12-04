package cn.sleepystar.mycalendar.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.WidgetClickBehavior
import cn.sleepystar.mycalendar.data.model.WidgetInstanceConfig
import cn.sleepystar.mycalendar.data.model.WidgetViewMode
import cn.sleepystar.mycalendar.MainActivity
import java.time.LocalDate

internal fun applyWidgetChrome(
    views: RemoteViews,
    rootViewId: Int,
    titleViewId: Int,
    subtitleViewId: Int?,
    accentColorArgb: Int,
    transparency: Int,
) {
    // Accent stays reserved for text and event bars; using it as an opaque background
    // makes the header illegible for many color choices.
    views.setInt(rootViewId, "setBackgroundColor", widgetPanelColor(transparency))
    views.setTextColor(titleViewId, accentColorArgb)
    subtitleViewId?.let { views.setTextColor(it, accentColorArgb) }
}

internal fun createBroadcastPendingIntent(context: Context, widgetId: Int, action: String, requestCodeSalt: Int): PendingIntent {
    val intent = Intent(context, CalendarWidgetProvider::class.java).apply {
        this.action = action
        data = android.net.Uri.parse("mycalendar://widget/$widgetId/action/$requestCodeSalt")
        putExtra(CalendarWidgetProvider.EXTRA_WIDGET_ID, widgetId)
        addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
    }
    return PendingIntent.getBroadcast(context, widgetId * 10 + requestCodeSalt, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

internal fun createConfigPendingIntent(context: Context, widgetId: Int, requestCodeSalt: Int): PendingIntent {
    val intent = Intent(context, WidgetConfigActivity::class.java).apply {
        data = android.net.Uri.parse("mycalendar://widget/$widgetId/config")
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return PendingIntent.getActivity(context, widgetId * 10 + requestCodeSalt, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

internal fun createRootPendingIntent(context: Context, config: WidgetInstanceConfig, focusDate: LocalDate): PendingIntent {
    val route = when (config.clickBehavior) {
        WidgetClickBehavior.TODAY -> "home?date=${LocalDate.now()}"
        WidgetClickBehavior.SPECIFIC_DATE -> "home?date=${config.targetDate ?: focusDate}"
        WidgetClickBehavior.HOME -> "home"
    }
    return widgetActivityIntent(context, config.widgetId, "root", route)
}

internal fun widgetActivityIntent(context: Context, widgetId: Int, key: String, route: String): PendingIntent {
    val intent = MainActivity.createDeepLinkIntent(context, route, identity = "widget/$widgetId/$key")
    return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

internal fun defaultWidgetConfig(widgetId: Int) = WidgetInstanceConfig(
    widgetId = widgetId,
    viewMode = WidgetViewMode.MONTH,
    sizePreset = "4x4",
    transparency = 24,
    showLunar = true,
    showHoliday = true,
    showWeekNumber = true,
    clickBehavior = WidgetClickBehavior.HOME,
    targetDate = null,
    accentColorArgb = 0xFF6750A4.toInt(),
    updatedAtEpochMillis = System.currentTimeMillis(),
)

internal fun formatWidgetEventText(instance: cn.sleepystar.mycalendar.data.model.CalendarEventInstance): String =
    if (instance.allDay) "${instance.title} · 全天" else "${instance.start.toLocalTime()} ${instance.title}"
