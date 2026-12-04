package cn.sleepystar.mycalendar.widget

import android.content.Context
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.R
import cn.sleepystar.mycalendar.util.*
import java.time.LocalDate

suspend fun buildRemoteViews(context: Context, app: CalendarAppContainer, widgetId: Int): RemoteViews =
    buildRemoteViews(context, loadWidgetSnapshot(context, app, widgetId))

internal fun buildRemoteViews(context: Context, snapshot: WidgetSnapshot): RemoteViews = with(snapshot) {
    val layouts = hostSizes.associateWith { host ->
        if (config.viewMode == WidgetViewMode.MONTH) monthViews(context, config, focus, grid, instances, holidays,
            host, monthCanvasSize(host, context.resources.displayMetrics.density, hostSizes.size), today)
        else listViews(context, config, focus, range, instances, holidays, weekStart, host)
    }
    when {
        layouts.size == 1 -> layouts.values.first()
        Build.VERSION.SDK_INT >= 31 -> RemoteViews(layouts.mapKeys { SizeF(it.key.width.toFloat(), it.key.height.toFloat()) })
        else -> RemoteViews(layouts.values.last(), layouts.values.first())
    }
}

private fun monthViews(context: Context, config: WidgetInstanceConfig, focus: LocalDate, grid: List<List<LocalDate>>,
    instances: List<CalendarEventInstance>, holidays: Map<LocalDate, HolidayInfo>, host: WidgetHostSize,
    size: MonthCanvasSize, today: LocalDate): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_calendar_month)
    applyWidgetChrome(views, R.id.widget_root_month, R.id.widget_month_title, null, config.accentColorArgb, config.transparency)
    views.setTextViewText(R.id.widget_month_title, if (host.width < 250) "${focus.year}/${focus.monthValue}" else "${focus.year}年${focus.monthValue}月")
    views.setContentDescription(R.id.widget_month_title, "${focus.year}年${focus.monthValue}月")
    views.setOnClickPendingIntent(R.id.widget_month_title, createRootPendingIntent(context, config, focus))
    views.setOnClickPendingIntent(R.id.widget_month_prev, createBroadcastPendingIntent(context, config.widgetId, CalendarWidgetProvider.ACTION_PREVIOUS_MONTH, 1))
    views.setOnClickPendingIntent(R.id.widget_month_next, createBroadcastPendingIntent(context, config.widgetId, CalendarWidgetProvider.ACTION_NEXT_MONTH, 2))
    views.setOnClickPendingIntent(R.id.widget_month_today, createBroadcastPendingIntent(context, config.widgetId, CalendarWidgetProvider.ACTION_TODAY, 3))
    views.setOnClickPendingIntent(R.id.widget_month_settings, createConfigPendingIntent(context, config.widgetId, 4))
    val bitmap = renderMonthBitmap(focus, grid, instances, holidays, config, size, today)
    // Keep all six weeks in one image, independent of host recycling/measurement of child rows.
    // Fixed transparent cells above it retain the 42 individual date click targets.
    views.setImageViewBitmap(R.id.widget_month_bitmap, bitmap)
    grid.forEachIndexed { rowIndex, week ->
        views.setViewVisibility(monthWeekNumberIds[rowIndex], if (config.showWeekNumber) View.VISIBLE else View.GONE)
        week.forEachIndexed { col, date ->
            val id = monthDateCellIds[rowIndex][col]
            views.setContentDescription(id, "$date，${dayKind(date, holidays[date]).label}")
            views.setOnClickPendingIntent(id, widgetActivityIntent(context, config.widgetId, "date/$date", "home?date=$date"))
        }
    }
    return views
}

private fun listViews(context: Context, config: WidgetInstanceConfig, focus: LocalDate, range: Pair<LocalDate, LocalDate>,
    instances: List<CalendarEventInstance>, holidays: Map<LocalDate, HolidayInfo>, weekStart: WeekStartDay, host: WidgetHostSize): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_calendar)
    applyWidgetChrome(views, R.id.widget_root, R.id.widget_title, R.id.widget_subtitle, config.accentColorArgb, config.transparency)
    views.setTextViewText(R.id.widget_title, if (config.viewMode == WidgetViewMode.WEEK)
        "${range.first.monthValue}/${range.first.dayOfMonth} — ${range.second.monthValue}/${range.second.dayOfMonth}" else focus.toString())
    views.setTextViewTextSize(R.id.widget_title, android.util.TypedValue.COMPLEX_UNIT_SP, 16 * config.dateFontScale)
    val info = holidays[focus]
    val summary = listOfNotNull(if (config.showLunar) info?.lunarText else null,
        if (config.showHoliday) info?.holidayName ?: info?.traditionalFestivalText ?: info?.gregorianFestivalText ?: info?.solarTermText else null,
        if (config.showWeekNumber) "第 ${focus.get(java.time.temporal.WeekFields.of(if (weekStart == WeekStartDay.MONDAY) java.time.DayOfWeek.MONDAY else java.time.DayOfWeek.SUNDAY, 4).weekOfWeekBasedYear())} 周" else null)
    val fontScale = context.resources.configuration.fontScale * config.fontScale
    val headerHeight = 26 + 18 * context.resources.configuration.fontScale * 1.4f + 11 * fontScale * 1.4f
    val visibleCount = ((host.height - headerHeight) / (18 + 13 * fontScale * 1.4f)).toInt().coerceIn(0, 3)
    val hiddenCount = (instances.size - visibleCount).coerceAtLeast(0)
    views.setTextViewText(R.id.widget_subtitle, (listOf(if (instances.isEmpty()) "暂无日程" else "${instances.size} 项${if (hiddenCount > 0) " · 点开查看全部" else "日程"}") + summary).joinToString(" · "))
    views.setTextViewTextSize(R.id.widget_subtitle, android.util.TypedValue.COMPLEX_UNIT_SP, 11 * config.fontScale)
    views.setOnClickPendingIntent(R.id.widget_root, createRootPendingIntent(context, config, focus))
    listOf(R.id.widget_event_1, R.id.widget_event_2, R.id.widget_event_3).forEachIndexed { index, id ->
        val instance = instances.getOrNull(index).takeIf { index < visibleCount }
        views.setViewVisibility(id, if (instance == null) View.GONE else View.VISIBLE)
        if (instance != null) {
            views.setTextViewText(id, "${instance.start.monthValue}/${instance.start.dayOfMonth} ${formatWidgetEventText(instance)}")
            views.setTextViewTextSize(id, android.util.TypedValue.COMPLEX_UNIT_SP, 13 * config.fontScale)
            views.setTextColor(id, android.graphics.Color.rgb(35, 35, 35))
            val day = maxOf(range.first, instance.start.toLocalDate())
            views.setInt(id, "setBackgroundColor", dayKind(day, holidays[day]).tintArgb)
            views.setOnClickPendingIntent(id, widgetActivityIntent(context, config.widgetId, "event/${instance.id}/${instance.occurrenceDate}", "event/detail/${instance.id}?occurrenceDate=${instance.occurrenceDate}"))
        }
    }
    return views
}
