package cn.sleepystar.mycalendar.widget

import android.content.Context
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.util.*
import java.security.MessageDigest
import java.time.LocalDate

/** All inputs affecting the image or its click targets, captured before drawing. */
internal data class WidgetSnapshot(
    val config: WidgetInstanceConfig,
    val focus: LocalDate,
    val today: LocalDate,
    val grid: List<List<LocalDate>>,
    val range: Pair<LocalDate, LocalDate>,
    val instances: List<CalendarEventInstance>,
    val holidays: Map<LocalDate, HolidayInfo>,
    val weekStart: WeekStartDay,
    val hostSizes: List<WidgetHostSize>,
    val resourceConfiguration: String,
) {
    // Version the rendering contract so an app update also invalidates persisted images.
    fun fingerprint(): String = MessageDigest.getInstance("SHA-256")
        .digest(("v6:$this").toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}

internal suspend fun loadWidgetSnapshot(context: Context, app: CalendarAppContainer, widgetId: Int): WidgetSnapshot {
    val config = (app.calendarRepository.getWidgetConfig(widgetId) ?: defaultWidgetConfig(widgetId))
        .copy(updatedAtEpochMillis = 0) // Saving the same appearance is not a visual change.
    val settings = app.settingsRepository.getCurrent()
    val today = LocalDate.now()
    val focus = config.displayedMonth ?: today
    val grid = buildMonthGrid(focus.withDayOfMonth(1), settings.weekStartDay)
    val range = when (config.viewMode) {
        WidgetViewMode.MONTH -> grid.first().first() to grid.last().last()
        WidgetViewMode.WEEK -> weekDays(focus, settings.weekStartDay).let { it.first() to it.last() }
        WidgetViewMode.DAY -> focus to focus
    }
    val events = app.calendarRepository.getAllEvents().filter { settings.readSystemCalendarEnabled || it.sourceType == EventSourceType.LOCAL }
    return WidgetSnapshot(config, focus, today, grid, range, expandEventsForRange(events, range.first, range.second),
        app.calendarRepository.getHolidayInfo(range.first, range.second).associateBy { it.date }, settings.weekStartDay,
        widgetHostSizes(context, widgetId, config.sizePreset), context.resources.configuration.let {
            "${it.densityDpi}/${it.fontScale}/${it.locales.toLanguageTags()}/${it.uiMode}/${it.layoutDirection}"
        })
}

/** Provider work is separate from rendering, so appearance changes never wait for a calendar sync. */
internal suspend fun syncWidgetSystemEvents(app: CalendarAppContainer, widgetId: Int) {
    val settings = app.settingsRepository.getCurrent()
    if (!settings.readSystemCalendarEnabled) return
    val config = app.calendarRepository.getWidgetConfig(widgetId) ?: defaultWidgetConfig(widgetId)
    val focus = config.displayedMonth ?: LocalDate.now()
    val range = when (config.viewMode) {
        WidgetViewMode.MONTH -> buildMonthGrid(focus, settings.weekStartDay).let { it.first().first() to it.last().last() }
        WidgetViewMode.WEEK -> weekDays(focus, settings.weekStartDay).let { it.first() to it.last() }
        WidgetViewMode.DAY -> focus to focus
    }
    app.calendarRepository.syncSystemEvents(range.first, range.second, notifyWidgets = false)
}
