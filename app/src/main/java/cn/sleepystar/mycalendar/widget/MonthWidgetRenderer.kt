package cn.sleepystar.mycalendar.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.WidgetInstanceConfig
import cn.sleepystar.mycalendar.data.provider.LunarTextProvider
import cn.sleepystar.mycalendar.util.buildWeekBandLayout
import cn.sleepystar.mycalendar.util.dayKind
import java.time.LocalDate
import java.time.temporal.WeekFields

internal fun renderMonthBitmap(
    focusDate: LocalDate, grid: List<List<LocalDate>>, instances: List<CalendarEventInstance>,
    holidays: Map<LocalDate, HolidayInfo>, config: WidgetInstanceConfig,
    size: MonthCanvasSize, today: LocalDate = LocalDate.now(),
): Bitmap {
    val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val geometry = MonthWidgetGeometry(size, config)
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = widgetBackgroundTint(Color.argb(40, 90, 90, 90), config.transparency)
        strokeWidth = size.density.coerceAtLeast(0.5f)
        style = Paint.Style.STROKE
    }
    val accent = config.accentColorArgb
    text.color = accent
    text.textSize = minOf(11 * size.density, size.header * 0.65f)
    weekdayLabels(grid.first().first().dayOfWeek == java.time.DayOfWeek.SUNDAY).forEachIndexed { column, label ->
        val left = geometry.columnLeft(column).toFloat()
        canvas.drawText(label, left + (geometry.cellWidth - text.measureText(label)) / 2,
            centeredBaseline(0f, size.header.toFloat(), text), text)
    }
    grid.forEachIndexed { row, week ->
        val top = geometry.rowTop(row).toFloat()
        val bottom = geometry.rowTop(row + 1).toFloat()
        val layout = buildWeekBandLayout(week, instances, geometry.visibleLanes)
        canvas.save()
        canvas.clipRect(0f, top, size.width.toFloat(), bottom)
        if (config.showWeekNumber) {
            text.color = accent
            text.textSize = minOf(geometry.dateSize * 0.75f, geometry.weekWidth / 2.3f)
            val number = week.first().get(WeekFields.of(week.first().dayOfWeek, 4).weekOfWeekBasedYear()).toString()
            canvas.drawText(number, (geometry.weekWidth - text.measureText(number)) / 2,
                centeredBaseline(top + geometry.padding, geometry.dateLineHeight, text), text)
        }
        week.forEachIndexed { column, date ->
            val left = geometry.columnLeft(column).toFloat()
            val right = geometry.columnLeft(column + 1).toFloat()
            // Date categories remain visible on a transparent panel, independently of holiday text.
            fill.color = dayKind(date, holidays[date]).tintArgb
            canvas.drawRect(left, top, right, bottom, fill)
            if (date == today) {
                fill.color = widgetBackgroundTint(Color.argb(65, Color.red(accent), Color.green(accent), Color.blue(accent)), config.transparency)
                canvas.drawRect(left, top, right, bottom, fill)
            }
            canvas.drawRect(left, top, right, bottom, line)
            val pad = geometry.padding
            text.color = if (date.month == focusDate.month && date.year == focusDate.year) accent else Color.rgb(120, 120, 120)
            text.textSize = geometry.dateSize
            fitLineHeight(text, geometry.dateLineHeight)
            val dateText = date.dayOfMonth.toString()
            val dateFont = text.textSize
            val dateWidth = text.measureText(dateText)
            val overflow = layout.overflowCountByDate[date] ?: 0
            val countText = if (overflow > 0) "+$overflow" else ""
            val countFont = minOf(8 * size.density, dateFont * 0.7f)
            text.textSize = countFont
            // Keep the complete count beside two-digit dates, including in narrow cells.
            val combinedWidth = dateWidth + text.measureText(countText)
            val fit = minOf(1f, ((right - left - 3 * pad) / combinedWidth).coerceAtLeast(0f))
            text.textSize = dateFont * fit
            canvas.drawText(dateText, left + pad, centeredBaseline(top + pad, geometry.dateLineHeight, text), text)
            if (overflow > 0) {
                text.textSize = countFont * fit
                canvas.drawText(countText, right - pad - text.measureText(countText),
                    centeredBaseline(top + pad, geometry.dateLineHeight, text), text)
            }
            if (geometry.showSummary) {
                val info = holidays[date]
                val holiday = if (config.showHoliday) info?.holidayName ?: info?.traditionalFestivalText
                    ?: info?.gregorianFestivalText ?: info?.solarTermText else null
                val lunar = if (holiday.isNullOrBlank() && config.showLunar) LunarTextProvider.lunarDisplay(date) else null
                val label = holiday?.let { (info?.holidayLabel?.let { badge -> "$badge·" } ?: "") + it } ?: lunar?.text.orEmpty()
                text.textSize = geometry.summarySize
                text.color = accent
                fitLineHeight(text, geometry.summaryLineHeight)
                val summaryTop = top + pad + geometry.dateLineHeight
                val available = right - left - 4 * pad
                val fitted = truncateToWidth(label, text, available)
                canvas.drawText(fitted, left + 2 * pad,
                    centeredBaseline(summaryTop, geometry.summaryLineHeight, text), text)
                if (lunar?.isMonthStart == true && fitted.isNotEmpty()) {
                    canvas.drawRect(left + pad, summaryTop, left + 3 * pad + text.measureText(fitted),
                        summaryTop + geometry.summaryLineHeight, line)
                }
            }
        }
        layout.visibleSegments.forEach { segment ->
            val left = geometry.columnLeft(segment.startIndex).toFloat()
            val right = geometry.columnLeft(segment.endIndex + 1).toFloat()
            val barTop = top + geometry.barsTop + segment.laneIndex * geometry.lanePitch
            val rect = RectF(left, barTop, right, barTop + geometry.barHeight)
            val color = segment.instance.colorArgb
            fill.color = Color.argb(190, Color.red(color), Color.green(color), Color.blue(color))
            canvas.drawRect(rect, fill)
            val marker = (2 * size.density).coerceAtLeast(0.5f)
            fill.color = darkerColor(color)
            canvas.drawRect(left, barTop, left + marker, rect.bottom, fill)
            text.color = contrastingTextColor(color)
            text.textSize = geometry.barHeight * 0.78f
            fitLineHeight(text, geometry.barHeight)
            val leading = if (segment.continuesBefore) text.measureText("‹") else 0f
            val trailing = if (segment.continuesAfter) text.measureText("›") else 0f
            val contentLeft = left + marker + geometry.padding
            val contentRight = right - geometry.padding
            val titleLeft = contentLeft + leading
            val titleRight = contentRight - trailing
            val baseline = centeredBaseline(barTop, geometry.barHeight, text)
            // Clip at the bar boundary, including partial glyphs, instead of spending space on an ellipsis.
            if (titleRight > titleLeft) {
                canvas.save()
                canvas.clipRect(titleLeft, barTop, titleRight, rect.bottom)
                canvas.drawText(segment.instance.title, titleLeft, baseline, text)
                canvas.restore()
            }
            if (segment.continuesBefore) canvas.drawText("‹", contentLeft, baseline, text)
            if (segment.continuesAfter) canvas.drawText("›", contentRight - trailing, baseline, text)
        }
        canvas.restore()
    }
    return bitmap
}

private fun fitLineHeight(paint: Paint, height: Float) {
    val metrics = paint.fontMetrics
    val actual = metrics.bottom - metrics.top
    if (actual > height) paint.textSize *= height / actual
}

private fun centeredBaseline(top: Float, height: Float, paint: Paint): Float =
    top + (height - paint.fontMetrics.bottom - paint.fontMetrics.top) / 2

internal fun weekdayLabels(sundayFirst: Boolean): List<String> =
    if (sundayFirst) listOf("日", "一", "二", "三", "四", "五", "六") else listOf("一", "二", "三", "四", "五", "六", "日")

internal fun contrastingTextColor(color: Int): Int =
    if ((0.2126 * Color.red(color) + 0.7152 * Color.green(color) + 0.0722 * Color.blue(color)) / 255 > 0.55) Color.BLACK else Color.WHITE

internal fun darkerColor(color: Int): Int = Color.rgb(
    (Color.red(color) * 0.62f).toInt(), (Color.green(color) * 0.62f).toInt(), (Color.blue(color) * 0.62f).toInt())

internal fun truncateToWidth(value: String, paint: Paint, width: Float): String {
    if (paint.measureText(value) <= width) return value
    val ellipsis = "…"
    if (paint.measureText(ellipsis) > width) return ""
    var end = paint.breakText(value, true, width - paint.measureText(ellipsis), null)
    if (end in 1 until value.length && Character.isHighSurrogate(value[end - 1])) end--
    return value.take(end) + ellipsis
}
