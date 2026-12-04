package cn.sleepystar.mycalendar.widget

import cn.sleepystar.mycalendar.data.model.WidgetInstanceConfig
import kotlin.math.floor

/** Geometry shared by drawing and slicing. All rows and glyphs stay inside their own date cells. */
internal class MonthWidgetGeometry(val size: MonthCanvasSize, config: WidgetInstanceConfig) {
    val weekWidth = if (config.showWeekNumber) (size.width * 0.075f).toInt() else 0
    val cellWidth = (size.width - weekWidth) / 7f
    val cellHeight = (size.height - size.header) / 6f
    val padding = minOf(size.density, cellHeight * 0.04f)
    val showSummary = (config.showLunar || config.showHoliday) && cellHeight >= 26f * size.density
    val dateSize = minOf(12f * size.density * config.dateFontScale, cellWidth * 0.44f,
        cellHeight * if (showSummary) 0.32f else 0.58f).coerceAtLeast(1f)
    val summarySize = minOf(8f * size.density * config.fontScale, cellWidth / 4.2f,
        cellHeight * 0.23f).coerceAtLeast(1f)
    val dateLineHeight = dateSize * 1.15f
    val summaryLineHeight = if (showSummary) summarySize * 1.15f else 0f
    val barsTop = padding + dateLineHeight + summaryLineHeight + padding
    val barHeight = (10f * size.density * config.fontScale.coerceIn(0.8f, 1.4f)).coerceAtLeast(1f)
    val lanePitch = barHeight + size.density
    val visibleLanes = floor(((cellHeight - barsTop - padding + size.density) / lanePitch).coerceAtLeast(0f)).toInt().coerceIn(0, 3)

    fun rowTop(row: Int): Int = size.header + (size.height - size.header) * row / 6
    fun columnLeft(column: Int): Int = weekWidth + (size.width - weekWidth) * column / 7
}
