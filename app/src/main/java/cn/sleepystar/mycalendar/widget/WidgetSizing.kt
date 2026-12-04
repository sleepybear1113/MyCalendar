package cn.sleepystar.mycalendar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class WidgetHostSize(val width: Int, val height: Int)
internal data class MonthCanvasSize(val width: Int, val height: Int, val density: Float) {
    val header: Int get() = (18 * density).roundToInt().coerceIn(1, height - 6)
}

internal fun widgetHostSizes(context: Context, widgetId: Int, preset: String): List<WidgetHostSize> =
    widgetHostSizes(AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId), preset)

internal fun widgetHostSizes(options: Bundle, preset: String): List<WidgetHostSize> {
    if (Build.VERSION.SDK_INT >= 31) {
        @Suppress("DEPRECATION")
        val exact = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            .orEmpty().filter { it.width.isFinite() && it.height.isFinite() && it.width > 0 && it.height > 0 }
            .map { WidgetHostSize(it.width.roundToInt(), it.height.roundToInt()) }.distinct().take(16)
        if (exact.isNotEmpty()) return exact
    }
    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minW)
    val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minH)
    // Android's min width and min height usually describe DIFFERENT orientations.
    if (minW > 0 && minH > 0) return listOf(WidgetHostSize(minW, maxH.coerceAtLeast(minH)),
        WidgetHostSize(maxW.coerceAtLeast(minW), minH)).distinct()
    return listOf(when (preset) {
        "2x2" -> WidgetHostSize(180, 180)
        "4x2" -> WidgetHostSize(280, 180)
        "5x4" -> WidgetHostSize(350, 280)
        "6x4" -> WidgetHostSize(420, 280)
        else -> WidgetHostSize(280, 280)
    })
}

internal fun monthCanvasSize(host: WidgetHostSize, density: Float, layoutCount: Int): MonthCanvasSize {
    val widthDp = (host.width - 12).coerceAtLeast(48)
    val heightDp = (host.height - 44).coerceAtLeast(36) // 6 dp padding + 32 dp toolbar + 6 dp padding.
    val area = widthDp.toDouble() * heightDp * density * density
    val budget = 720_000.0 / layoutCount.coerceAtLeast(1)
    val scale = density * minOf(1.0, sqrt(budget / area)).toFloat()
    return MonthCanvasSize((widthDp * scale).roundToInt().coerceAtLeast(7),
        (heightDp * scale).roundToInt().coerceAtLeast(12), scale)
}
