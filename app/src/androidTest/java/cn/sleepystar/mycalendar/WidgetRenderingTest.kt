package cn.sleepystar.mycalendar

import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ImageView
import cn.sleepystar.mycalendar.widget.monthDateCellIds
import java.time.LocalDate
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cn.sleepystar.mycalendar.widget.buildRemoteViews
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetRenderingTest {
    @Test fun monthWidgetInflatesSixRowsWithFortyTwoClickableDates() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        AppContainer.init(context)
        val remote = buildRemoteViews(context, AppContainer.instance!!, 987654)
        instrumentation.runOnMainSync {
            val root = remote.apply(context, LinearLayout(context))
            val rows = root.findViewById<ViewGroup>(R.id.widget_month_rows)
            assertEquals(6, rows.childCount)
            assertNotNull(root.findViewById<ImageView>(R.id.widget_month_bitmap).drawable)
            val ids = mutableSetOf<Int>()
            val dates = mutableListOf<LocalDate>()
            for (row in 0 until 6) {
                val group = rows.getChildAt(row) as ViewGroup
                assertEquals(8, group.childCount)
                for (col in 1..7) {
                    val cell = group.getChildAt(col) as ImageView
                    assertTrue(cell.hasOnClickListeners())
                    assertTrue("Every date needs a unique host ID", ids.add(cell.id))
                    assertEquals(monthDateCellIds[row][col - 1], cell.id)
                    assertNull("Date targets must not hold slices of the month image", cell.drawable)
                    dates += LocalDate.parse(cell.contentDescription.toString().substringBefore('，'))
                }
            }
            assertEquals(List(42) { dates.first().plusDays(it.toLong()) }, dates)
            assertTrue("Month start must remain visible before the current week", LocalDate.now().withDayOfMonth(1) in dates)
            repeat(3) { remote.reapply(context, root) }
            assertEquals(6, rows.childCount)
            dates.forEachIndexed { index, date ->
                val cell = root.findViewById<ImageView>(monthDateCellIds[index / 7][index % 7])
                assertTrue(cell.contentDescription.toString().startsWith(date.toString()))
                assertTrue(cell.hasOnClickListeners())
            }
        }
    }
}
