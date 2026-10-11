package cn.sleepystar.mycalendar.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.RemoteViews
import androidx.activity.compose.setContent
import cn.sleepystar.mycalendar.AppContainer
import cn.sleepystar.mycalendar.MainActivity
import cn.sleepystar.mycalendar.R
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.WidgetClickBehavior
import cn.sleepystar.mycalendar.data.model.WidgetInstanceConfig
import cn.sleepystar.mycalendar.data.model.WidgetViewMode
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.data.provider.LunarTextProvider
import cn.sleepystar.mycalendar.reminder.pendingIntentImmutableFlag
import cn.sleepystar.mycalendar.ui.screens.WidgetConfigScreen
import cn.sleepystar.mycalendar.util.WeekBandSegment
import cn.sleepystar.mycalendar.util.buildMonthGrid
import cn.sleepystar.mycalendar.util.buildWeekBandLayout
import cn.sleepystar.mycalendar.util.expandEventsForRange
import cn.sleepystar.mycalendar.util.weekDays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.IsoFields
import kotlin.math.max
import kotlin.math.roundToInt

class CalendarWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        AppContainer.init(context)
        val app = AppContainer.instance
        runBlocking(Dispatchers.IO) {
            appWidgetIds.forEach { widgetId ->
                appWidgetManager.updateAppWidget(widgetId, buildRemoteViews(context, app, widgetId))
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        AppContainer.init(context)
        val app = AppContainer.instance ?: return
        runBlocking(Dispatchers.IO) {
            appWidgetIds.forEach { app.calendarRepository.deleteWidgetConfig(it) }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        AppContainer.init(context)
        runBlocking(Dispatchers.IO) {
            appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, AppContainer.instance, appWidgetId))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        AppContainer.init(context)
        when (intent.action) {
            ACTION_REFRESH, Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))
                onUpdate(context, manager, ids)
            }
            ACTION_PREVIOUS_MONTH, ACTION_NEXT_MONTH, ACTION_TODAY -> {
                val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    runBlocking(Dispatchers.IO) {
                        AppContainer.instance?.let { app ->
                            val current = app.calendarRepository.getWidgetConfig(widgetId) ?: defaultWidgetConfig(widgetId)
                            val currentDate = current.targetDate ?: LocalDate.now()
                            val nextDate = when (intent.action) {
                                ACTION_PREVIOUS_MONTH -> currentDate.minusMonths(1).withDayOfMonth(1)
                                ACTION_NEXT_MONTH -> currentDate.plusMonths(1).withDayOfMonth(1)
                                else -> LocalDate.now().withDayOfMonth(1)
                            }
                            app.calendarRepository.upsertWidgetConfig(
                                current.copy(
                                    targetDate = nextDate,
                                    updatedAtEpochMillis = System.currentTimeMillis(),
                                )
                            )
                        }
                    }
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_REFRESH = "cn.sleepystar.mycalendar.widget.ACTION_REFRESH"
        const val ACTION_PREVIOUS_MONTH = "cn.sleepystar.mycalendar.widget.ACTION_PREVIOUS_MONTH"
        const val ACTION_NEXT_MONTH = "cn.sleepystar.mycalendar.widget.ACTION_NEXT_MONTH"
        const val ACTION_TODAY = "cn.sleepystar.mycalendar.widget.ACTION_TODAY"
        const val EXTRA_WIDGET_ID = "extra_widget_id"

        fun requestUpdate(context: Context) {
            context.sendBroadcast(Intent(context, CalendarWidgetProvider::class.java).apply { action = ACTION_REFRESH })
        }
    }
}

fun buildRemoteViews(context: Context, app: cn.sleepystar.mycalendar.CalendarAppContainer?, widgetId: Int): RemoteViews {
    val repository = app?.calendarRepository
    val config = runBlocking(Dispatchers.IO) {
        repository?.getWidgetConfig(widgetId) ?: defaultWidgetConfig(widgetId)
    }
    val date = config.targetDate ?: LocalDate.now().withDayOfMonth(1)
    val settings = runBlocking(Dispatchers.IO) { app?.settingsRepository?.getCurrent() }
    val visibleRange = when (config.viewMode) {
        WidgetViewMode.MONTH -> buildMonthGrid(date.withDayOfMonth(1), WeekStartDay.MONDAY).let { it.first().first() to it.last().last() }
        WidgetViewMode.WEEK -> weekDays(date, settings?.weekStartDay ?: WeekStartDay.MONDAY).let { it.first() to it.last() }
        WidgetViewMode.DAY -> date to date
    }
    if (settings?.readSystemCalendarEnabled == true) {
        runBlocking(Dispatchers.IO) {
            repository?.syncSystemEvents(visibleRange.first, visibleRange.second, notifyWidgets = false)
        }
    }
    val allEvents = runBlocking(Dispatchers.IO) {
        repository?.getAllEvents()
            .orEmpty()
            .let { events ->
                if (settings?.readSystemCalendarEnabled == true) events else {
                    events.filter { it.sourceType == cn.sleepystar.mycalendar.data.model.EventSourceType.LOCAL }
                }
            }
    }
    return if (config.viewMode == WidgetViewMode.MONTH) {
        buildMonthRemoteViews(
            context = context,
            config = config,
            focusDate = date,
            allEvents = allEvents,
            repository = repository,
        )
    } else {
        buildListRemoteViews(
            context = context,
            widgetId = widgetId,
            config = config,
            focusDate = date,
            allEvents = allEvents,
            weekStartDay = settings?.weekStartDay ?: WeekStartDay.MONDAY,
        )
    }
}

private fun buildListRemoteViews(
    context: Context,
    widgetId: Int,
    config: WidgetInstanceConfig,
    focusDate: LocalDate,
    allEvents: List<cn.sleepystar.mycalendar.data.model.CalendarEvent>,
    weekStartDay: WeekStartDay,
): RemoteViews {
    val events = expandEventsForRange(allEvents, focusDate, focusDate).take(3)
    val views = RemoteViews(context.packageName, R.layout.widget_calendar)
    views.setTextViewText(R.id.widget_title, when (config.viewMode) {
        WidgetViewMode.WEEK -> weekDays(focusDate, weekStartDay).let { week ->
            val first = week.first()
            val last = week.last()
            if (first.monthValue == last.monthValue) {
                "${first.monthValue}月${first.dayOfMonth}日–${last.dayOfMonth}日"
            } else {
                "${first.monthValue}月${first.dayOfMonth}日–${last.monthValue}月${last.dayOfMonth}日"
            }
        }
        else -> "${focusDate.monthValue}月${focusDate.dayOfMonth}日"
    })
    views.setTextViewText(R.id.widget_subtitle, when (config.clickBehavior) {
        WidgetClickBehavior.HOME -> "点击打开首页"
        WidgetClickBehavior.TODAY -> "点击打开今天"
        WidgetClickBehavior.SPECIFIC_DATE -> "点击打开指定日期"
    })
    applyWidgetChrome(views, R.id.widget_root, R.id.widget_title, R.id.widget_subtitle, config.accentColorArgb, config.transparency)
    val rootRoute = when (config.clickBehavior) {
        WidgetClickBehavior.TODAY -> "home?date=${LocalDate.now()}"
        WidgetClickBehavior.SPECIFIC_DATE -> "home?date=${config.targetDate ?: focusDate}"
        else -> "home"
    }
    views.setOnClickPendingIntent(
        R.id.widget_root,
        PendingIntent.getActivity(context, widgetId, MainActivity.createDeepLinkIntent(context, rootRoute), PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentImmutableFlag()),
    )
    views.setViewVisibility(R.id.widget_month_calendar, android.view.View.GONE)
    views.setViewVisibility(R.id.widget_list_container, android.view.View.VISIBLE)
    listOf(R.id.widget_event_1, R.id.widget_event_2, R.id.widget_event_3).forEachIndexed { index, viewId ->
        val instance = events.getOrNull(index)
        if (instance == null) {
            views.setViewVisibility(viewId, android.view.View.GONE)
        } else {
            views.setViewVisibility(viewId, android.view.View.VISIBLE)
            views.setTextViewText(viewId, formatWidgetEventText(instance))
            views.setTextColor(viewId, config.accentColorArgb)
            val clickIntent = MainActivity.createDeepLinkIntent(context, "event/detail/${instance.id}?occurrenceDate=${instance.occurrenceDate}")
            views.setOnClickPendingIntent(viewId, PendingIntent.getActivity(context, widgetId * 10 + index, clickIntent, PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentImmutableFlag()))
        }
    }
    return views
}

private fun buildMonthRemoteViews(
    context: Context,
    config: WidgetInstanceConfig,
    focusDate: LocalDate,
    allEvents: List<cn.sleepystar.mycalendar.data.model.CalendarEvent>,
    repository: cn.sleepystar.mycalendar.data.repository.CalendarRepository?,
): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_calendar_month)
    val monthStart = focusDate.withDayOfMonth(1)
    val grid = buildMonthGrid(monthStart, WeekStartDay.MONDAY)
    val rangeStart = grid.first().first()
    val rangeEnd = grid.last().last()
    val holidayMap = runBlocking(Dispatchers.IO) {
        repository?.getHolidayInfo(rangeStart, rangeEnd).orEmpty().associateBy(HolidayInfo::date)
    }
    val monthInstances = expandEventsForRange(allEvents, rangeStart, rangeEnd)
    val bitmap = renderMonthBitmap(
        context = context,
        focusDate = monthStart,
        grid = grid,
        monthInstances = monthInstances,
        holidayMap = holidayMap,
        config = config,
    )
    views.setTextViewText(R.id.widget_month_title, "${focusDate.year}年${focusDate.monthValue}月")
    applyWidgetChrome(views, R.id.widget_root_month, R.id.widget_month_title, null, config.accentColorArgb, config.transparency)
    views.setImageViewBitmap(R.id.widget_month_bitmap, bitmap)
    views.setOnClickPendingIntent(R.id.widget_root_month, createRootPendingIntent(context, config, focusDate))
    views.setOnClickPendingIntent(R.id.widget_month_prev, createBroadcastPendingIntent(context, config.widgetId, CalendarWidgetProvider.ACTION_PREVIOUS_MONTH, 1))
    views.setOnClickPendingIntent(R.id.widget_month_next, createBroadcastPendingIntent(context, config.widgetId, CalendarWidgetProvider.ACTION_NEXT_MONTH, 2))
    views.setOnClickPendingIntent(R.id.widget_month_today, createBroadcastPendingIntent(context, config.widgetId, CalendarWidgetProvider.ACTION_TODAY, 3))
    views.setOnClickPendingIntent(R.id.widget_month_settings, createConfigPendingIntent(context, config.widgetId, 4))
    return views
}

private fun renderMonthBitmap(
    context: Context,
    focusDate: LocalDate,
    grid: List<List<LocalDate>>,
    monthInstances: List<cn.sleepystar.mycalendar.data.model.CalendarEventInstance>,
    holidayMap: Map<LocalDate, HolidayInfo>,
    config: WidgetInstanceConfig,
): Bitmap {
    val size = widgetMonthBitmapSize(context, config.widgetId, config.sizePreset)
    return renderMonthBitmap(focusDate, grid, monthInstances, holidayMap, config, size)
}

private fun renderMonthBitmap(
    focusDate: LocalDate,
    grid: List<List<LocalDate>>,
    monthInstances: List<cn.sleepystar.mycalendar.data.model.CalendarEventInstance>,
    holidayMap: Map<LocalDate, HolidayInfo>,
    config: WidgetInstanceConfig,
    size: Pair<Int, Int>,
): Bitmap {
    val bitmap = Bitmap.createBitmap(size.first, size.second, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val width = size.first.toFloat()
    val height = size.second.toFloat()
    val weekNumberWidth = if (config.showWeekNumber) width * 0.075f else 0f
    val calendarWidth = width - weekNumberWidth
    val cellWidth = calendarWidth / 7f
    val headerHeight = max(28f, height * 0.065f)
    val cellHeight = (height - headerHeight) / 6f
    val mainTextSize = max(12f, minOf(cellWidth, cellHeight) * 0.28f) * config.dateFontScale
    val subTextSize = max(9f, mainTextSize * 0.68f) * config.fontScale
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = config.accentColorArgb
        textSize = mainTextSize
        isFakeBoldText = false
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = config.accentColorArgb
        textSize = subTextSize
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    // 农历摘要比普通摘要（节日/星期等）小一号，月历格子空间有限
    val lunarSubTextSize = max(7f, mainTextSize * 0.55f) * config.fontScale
    val lunarSubTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = config.accentColorArgb
        textSize = lunarSubTextSize
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val summaryBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = config.accentColorArgb
        strokeWidth = max(1f, lunarSubTextSize * 0.1f)
        style = Paint.Style.STROKE
    }
    val fadedTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(110, 80, 80, 80)
        textSize = mainTextSize
        isFakeBoldText = false
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(45, 255, 255, 255)
        strokeWidth = 1.5f
        style = Paint.Style.STROKE
    }
    val dateRowBottom = mainTextSize + max(2f, textPaint.descent())
    val todayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(
            72,
            android.graphics.Color.red(config.accentColorArgb),
            android.graphics.Color.green(config.accentColorArgb),
            android.graphics.Color.blue(config.accentColorArgb),
        )
        style = Paint.Style.FILL
    }
    val todayOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = config.accentColorArgb
        strokeWidth = max(2f, width * 0.003f)
        style = Paint.Style.STROKE
    }

    weekdayLabels().forEachIndexed { index, label ->
        canvas.drawText(label, weekNumberWidth + index * cellWidth + cellWidth / 2f - subTextPaint.measureText(label) / 2f, headerHeight * 0.72f, subTextPaint)
    }

    grid.forEachIndexed { rowIndex, week ->
        val weekTop = headerHeight + rowIndex * cellHeight
        val layout = buildWeekBandLayout(week, monthInstances, maxVisibleLanes = 3)
        if (config.showWeekNumber) {
            val weekNumber = week.first().get(IsoFields.WEEK_OF_WEEK_BASED_YEAR).toString()
            canvas.drawText(weekNumber, (weekNumberWidth - subTextPaint.measureText(weekNumber)) / 2f, weekTop + mainTextSize, subTextPaint)
        }
        week.forEachIndexed { columnIndex, date ->
            val left = weekNumberWidth + columnIndex * cellWidth
            val top = weekTop
            val rect = RectF(left, top, left + cellWidth, top + cellHeight)
            if (date == LocalDate.now()) {
                canvas.drawRect(rect, todayPaint)
                canvas.drawRect(rect, todayOutlinePaint)
            }
            canvas.drawRect(rect, linePaint)
            val paint = if (date.month == focusDate.month && date.year == focusDate.year) textPaint else fadedTextPaint
            val dateText = date.dayOfMonth.toString()
            val dateX = left + cellWidth * 0.1f
            val dateBaseline = top + mainTextSize
            canvas.drawText(dateText, dateX, dateBaseline, paint)
            var summary = ""
            var summaryBoxed = false
            var summaryIsLunar = false
            when {
                config.showHoliday && !holidayMap[date]?.festivalText.isNullOrBlank() -> summary = holidayMap[date]?.festivalText?.take(3).orEmpty()
                config.showLunar -> {
                    val lunar = LunarTextProvider.lunarDisplay(date)
                    summary = lunar.text
                    summaryBoxed = lunar.isMonthStart
                    summaryIsLunar = true
                }
            }
            if (summary.isNotBlank()) {
                canvas.save()
                canvas.clipRect(left, top, left + cellWidth, top + dateRowBottom)
                val summaryPaint = if (summaryIsLunar) lunarSubTextPaint else subTextPaint
                val summaryTextSize = if (summaryIsLunar) lunarSubTextSize else subTextSize
                val summaryX = dateX + paint.measureText(dateText) + 3f
                canvas.drawText(summary, summaryX, dateBaseline, summaryPaint)
                if (summaryBoxed) {
                    // 方框与文字的间隙，缩小使方框更紧贴文字
                    val boxPad = max(0.5f, summaryTextSize * 0.08f)
                    val boxRect = RectF(
                        summaryX - boxPad,
                        dateBaseline - summaryTextSize - boxPad,
                        summaryX + summaryPaint.measureText(summary) + boxPad,
                        dateBaseline + summaryPaint.descent() + boxPad,
                    )
                    canvas.drawRect(boxRect, summaryBoxPaint)
                }
                canvas.restore()
            }
            val overflow = layout.overflowCountByDate[date] ?: 0
            if (overflow > 0) canvas.drawText("+$overflow", left + cellWidth - subTextPaint.measureText("+$overflow") - 4f, top + cellHeight - 4f, subTextPaint)
        }
        layout.visibleSegments.groupBy(WeekBandSegment::laneIndex).forEach { (laneIndex, segments) ->
            segments.forEach { segment ->
                val barHeight = max(11f, minOf(22f, cellHeight * 0.16f))
                val barTop = weekTop + dateRowBottom + 1f + laneIndex * (barHeight + 1f)
                val left = weekNumberWidth + segment.startIndex * cellWidth
                val right = weekNumberWidth + (segment.endIndex + 1) * cellWidth
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(180, android.graphics.Color.red(segment.instance.colorArgb), android.graphics.Color.green(segment.instance.colorArgb), android.graphics.Color.blue(segment.instance.colorArgb))
                    style = Paint.Style.FILL
                }
                val barRect = RectF(left, barTop, right, barTop + barHeight)
                canvas.drawRect(barRect, barPaint)
                val markerWidth = max(2f, barHeight * 0.16f)
                val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkerColor(segment.instance.colorArgb)
                    style = Paint.Style.FILL
                }
                canvas.drawRect(RectF(barRect.left, barRect.top, barRect.left + markerWidth, barRect.bottom), markerPaint)
                if (barRect.width() >= cellWidth * 0.7f) {
                    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = contrastingTextColor(segment.instance.colorArgb)
                        textSize = max(8f, barHeight * 0.7f) * config.fontScale
                        isFakeBoldText = false
                        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                    }
                    canvas.save()
                    canvas.clipRect(barRect)
                    val title = truncateToWidth(segment.instance.title, titlePaint, barRect.width() - markerWidth - 6f)
                    canvas.drawText(title, barRect.left + markerWidth + 3f, barRect.centerY() - (titlePaint.ascent() + titlePaint.descent()) / 2f, titlePaint)
                    canvas.restore()
                }
            }
        }
    }
    return bitmap
}

private fun weekdayLabels(): List<String> = listOf("一", "二", "三", "四", "五", "六", "日")

private fun contrastingTextColor(backgroundColor: Int): Int {
    val luminance = (0.2126 * android.graphics.Color.red(backgroundColor) +
        0.7152 * android.graphics.Color.green(backgroundColor) +
        0.0722 * android.graphics.Color.blue(backgroundColor)) / 255.0
    return if (luminance > 0.55) android.graphics.Color.BLACK else android.graphics.Color.WHITE
}

private fun darkerColor(color: Int): Int = android.graphics.Color.rgb(
    (android.graphics.Color.red(color) * 0.62f).toInt(),
    (android.graphics.Color.green(color) * 0.62f).toInt(),
    (android.graphics.Color.blue(color) * 0.62f).toInt(),
)

private fun truncateToWidth(text: String, paint: Paint, maxWidth: Float): String {
    if (paint.measureText(text) <= maxWidth) return text
    var end = paint.breakText(text, true, maxWidth.coerceAtLeast(0f), null)
    if (end in 1 until text.length && Character.isHighSurrogate(text[end - 1])) end--
    return text.substring(0, end)
}

private fun applyWidgetChrome(
    views: RemoteViews,
    rootViewId: Int,
    titleViewId: Int,
    subtitleViewId: Int?,
    accentColorArgb: Int,
    transparency: Int,
) {
    val rootAlpha = (255f * (1f - (transparency.coerceIn(0, 100) / 100f))).toInt().coerceIn(0, 255)
    // Accent stays reserved for text and event bars; using it as an opaque background
    // makes the header illegible for many color choices.
    val backgroundColor = android.graphics.Color.argb(rootAlpha, 250, 248, 252)
    views.setInt(rootViewId, "setBackgroundColor", backgroundColor)
    views.setTextColor(titleViewId, accentColorArgb)
    subtitleViewId?.let { views.setTextColor(it, accentColorArgb) }
}

private fun createBroadcastPendingIntent(context: Context, widgetId: Int, action: String, requestCodeSalt: Int): PendingIntent {
    val intent = Intent(context, CalendarWidgetProvider::class.java).apply {
        this.action = action
        putExtra(CalendarWidgetProvider.EXTRA_WIDGET_ID, widgetId)
    }
    return PendingIntent.getBroadcast(context, widgetId * 10 + requestCodeSalt, intent, PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentImmutableFlag())
}

private fun createConfigPendingIntent(context: Context, widgetId: Int, requestCodeSalt: Int): PendingIntent {
    val intent = Intent(context, WidgetConfigActivity::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return PendingIntent.getActivity(context, widgetId * 10 + requestCodeSalt, intent, PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentImmutableFlag())
}

private fun createRootPendingIntent(context: Context, config: WidgetInstanceConfig, focusDate: LocalDate): PendingIntent {
    val route = when (config.clickBehavior) {
        WidgetClickBehavior.TODAY -> "home?date=${LocalDate.now()}"
        WidgetClickBehavior.SPECIFIC_DATE -> "home?date=${config.targetDate ?: focusDate}"
        WidgetClickBehavior.HOME -> "home"
    }
    val intent = MainActivity.createDeepLinkIntent(context, route)
    return PendingIntent.getActivity(context, config.widgetId, intent, PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentImmutableFlag())
}

private fun widgetMonthBitmapSize(context: Context?, widgetId: Int, sizePreset: String): Pair<Int, Int> {
    val fallback = when (sizePreset) {
        "2x2" -> 420 to 320
        "4x2" -> 720 to 360
        "5x4" -> 900 to 640
        "6x4" -> 1040 to 640
        else -> 800 to 620
    }
    if (context == null || widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || widgetId == 0) return fallback
    val density = context.resources.displayMetrics.density
    val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
    val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
    val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
    if (widthDp <= 0 || heightDp <= 0) return fallback
    val width = max(160, ((widthDp - 20).coerceAtLeast(80) * density).roundToInt())
    val height = max(100, ((heightDp - 78).coerceAtLeast(50) * density).roundToInt())
    val maxArea = 1_800_000
    val area = width.toLong() * height
    return if (area <= maxArea) width to height else {
        val scale = kotlin.math.sqrt(maxArea.toDouble() / area)
        max(160, (width * scale).roundToInt()) to max(100, (height * scale).roundToInt())
    }
}

private fun defaultWidgetConfig(widgetId: Int) = WidgetInstanceConfig(
    widgetId = widgetId,
    viewMode = WidgetViewMode.MONTH,
    sizePreset = "4x4",
    transparency = 24,
    showLunar = true,
    showHoliday = true,
    showWeekNumber = true,
    clickBehavior = WidgetClickBehavior.HOME,
    targetDate = LocalDate.now(),
    accentColorArgb = 0xFF6750A4.toInt(),
    updatedAtEpochMillis = System.currentTimeMillis(),
)

private fun formatWidgetEventText(instance: cn.sleepystar.mycalendar.data.model.CalendarEventInstance): String =
    if (instance.allDay) "${instance.title} · 全天" else "${instance.start.toLocalTime()} ${instance.title}"

class WidgetConfigActivity : androidx.activity.ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val result = Intent().apply { putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId) }
        setResult(RESULT_CANCELED, result)
        setContent {
            val app = AppContainer.instance ?: return@setContent
            WidgetConfigScreen(
                app = app,
                widgetId = widgetId,
                onDone = {
                    setResult(RESULT_OK, result)
                    CalendarWidgetProvider.requestUpdate(this)
                    finish()
                },
                onBack = { finish() },
            )
        }
    }
}



