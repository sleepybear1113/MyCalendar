package cn.sleepystar.mycalendar

import android.appwidget.AppWidgetManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.widget.*
import cn.sleepystar.mycalendar.util.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

class WidgetSizingTest {
    @Test fun dayAndWeekListsKeepVisibleRowsInsideTheWidgetWithLargeFonts() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val focus = LocalDate.of(2026, 10, 28)
        val grid = buildMonthGrid(focus, WeekStartDay.MONDAY)
        val instances = List(12) { index ->
            val event = sampleEvent("2026-10-28T09:00").copy(id = index + 1L, title = "很长的日程标题 $index")
            CalendarEventInstance(event, focus, event.start, event.end)
        }
        for (mode in listOf(WidgetViewMode.DAY, WidgetViewMode.WEEK)) {
            for (host in listOf(WidgetHostSize(180, 110), WidgetHostSize(180, 180), WidgetHostSize(280, 280), WidgetHostSize(380, 180))) {
                for (scale in listOf(1f, 1.6f)) {
                    val themed = context.createConfigurationContext(Configuration(context.resources.configuration).apply { fontScale = scale })
                    val config = defaultWidgetConfig(987653).copy(viewMode = mode, fontScale = scale, dateFontScale = scale)
                    val snapshot = WidgetSnapshot(config, focus, focus, grid, focus to focus.plusDays(6), instances,
                        emptyMap(), WeekStartDay.MONDAY, listOf(host), "test")
                    val views = buildRemoteViews(themed, snapshot)
                    instrumentation.runOnMainSync {
                        val root = views.apply(themed, LinearLayout(themed)) as ViewGroup
                        val width = (host.width * themed.resources.displayMetrics.density).roundToInt()
                        val height = (host.height * themed.resources.displayMetrics.density).roundToInt()
                        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                        root.layout(0, 0, width, height)
                        fun checkBounds(group: ViewGroup) {
                            for (i in 0 until group.childCount) {
                                val child = group.getChildAt(i)
                                if (child.visibility != View.VISIBLE) continue
                                assertTrue("$mode $host font $scale: ${child.id} clipped", child.height >= 0 && child.bottom <= group.height - group.paddingBottom)
                                if (child is TextView) assertTrue(child.height > 0)
                                if (child is ViewGroup) checkBounds(child)
                            }
                        }
                        checkBounds(root)
                        assertTrue(root.findViewById<TextView>(R.id.widget_subtitle).text.startsWith("12 项"))
                    }
                }
            }
        }
    }

    @Test fun sizeRangesPairPortraitWidthWithPortraitHeightAndPreferExactSizes() {
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 380)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 320)
        }
        assertEquals(listOf(WidgetHostSize(180, 320), WidgetHostSize(380, 180)), widgetHostSizes(options, "4x4"))
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            options.putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(240f, 270f), SizeF(390f, 190f)))
            assertEquals(listOf(WidgetHostSize(240, 270), WidgetHostSize(390, 190)), widgetHostSizes(options, "4x4"))
        }
    }

    @Test fun sixRowsTitleAndEventLanesFitSmallLargeAndLandscapeWidgets() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        AppContainer.init(context)
        val focus = LocalDate.of(2026, 10, 28)
        val grid = buildMonthGrid(focus, WeekStartDay.MONDAY)
        val events = List(5) { index -> sampleEvent("2026-09-01T09:00", EventRepeatRule.DAILY)
            .copy(id = index + 1L, title = "完整日程标题 $index", end = LocalDate.of(2026, 9, 3).atTime(10, 0)) }
        val instances = expandEventsForRange(events, grid.first().first(), grid.last().last())
        val holidays = AppContainer.instance!!.calendarRepository.getHolidayInfo(grid.first().first(), grid.last().last()).associateBy { it.date }
        val directory = File(context.getExternalFilesDir(null), "widget-previews").apply { mkdirs() }
        for (host in listOf(WidgetHostSize(180, 110), WidgetHostSize(180, 180), WidgetHostSize(280, 280), WidgetHostSize(420, 420), WidgetHostSize(380, 180))) {
            for (scale in listOf(1f, 1.6f)) {
                val themed = context.createConfigurationContext(Configuration(context.resources.configuration).apply { fontScale = scale })
                val config = defaultWidgetConfig(987652).copy(dateFontScale = scale, fontScale = scale)
                val snapshot = WidgetSnapshot(config, focus, focus, grid, grid.first().first() to grid.last().last(), instances,
                    holidays, WeekStartDay.MONDAY, listOf(host), "test")
                val views = buildRemoteViews(themed, snapshot)
                val canvasSize = monthCanvasSize(host, themed.resources.displayMetrics.density, 1)
                val geometry = MonthWidgetGeometry(canvasSize, config)
                if (host == WidgetHostSize(280, 280) && scale == 1f) assertTrue("Standard widget must retain event bars", geometry.visibleLanes >= 1)
                if (host == WidgetHostSize(420, 420)) assertTrue("Large widget must retain event bars even with large fonts", geometry.visibleLanes >= 1)
                assertEquals(canvasSize.height, geometry.rowTop(6))
                assertEquals(canvasSize.width, geometry.columnLeft(7))
                if (geometry.visibleLanes > 0) assertTrue(geometry.barsTop + (geometry.visibleLanes - 1) * geometry.lanePitch + geometry.barHeight <= geometry.cellHeight)
                instrumentation.runOnMainSync {
                    val root = views.apply(themed, LinearLayout(themed))
                    val width = (host.width * themed.resources.displayMetrics.density).roundToInt()
                    val height = (host.height * themed.resources.displayMetrics.density).roundToInt()
                    root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                    root.layout(0, 0, width, height)
                    val title = root.findViewById<TextView>(R.id.widget_month_title)
                    assertTrue("Month title clipped at $host, scale $scale", title.layout.getLineWidth(0) <= title.width + 1)
                    val rows = root.findViewById<ViewGroup>(R.id.widget_month_rows)
                    assertEquals(6, rows.childCount)
                    for (row in 0..5) {
                        val group = rows.getChildAt(row) as ViewGroup
                        assertTrue(group.height > 0 && group.bottom <= rows.height)
                        for (column in 1..7) {
                            val cell = group.getChildAt(column)
                            assertTrue(cell.width > 0 && cell.height > 0 && cell.right <= group.width)
                            assertTrue(cell.hasOnClickListeners())
                        }
                    }
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    root.draw(Canvas(bitmap))
                    File(directory, "month-${host.width}x${host.height}-$scale.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        }
    }
}
