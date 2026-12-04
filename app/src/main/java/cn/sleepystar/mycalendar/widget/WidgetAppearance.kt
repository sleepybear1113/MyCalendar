package cn.sleepystar.mycalendar.widget

/** Fade the panel, today highlight and grid. Date-category tints and foreground content stay visible. */
internal fun widgetBackgroundTint(argb: Int, transparency: Int): Int {
    val alpha = (argb ushr 24) * (100 - transparency.coerceIn(0, 100)) / 100
    return (argb and 0x00ffffff) or (alpha shl 24)
}

internal fun widgetPanelColor(transparency: Int): Int = widgetBackgroundTint(0xFFFAF8FC.toInt(), transparency)
