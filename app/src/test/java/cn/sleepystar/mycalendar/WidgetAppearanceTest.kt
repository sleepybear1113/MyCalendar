package cn.sleepystar.mycalendar

import cn.sleepystar.mycalendar.widget.widgetBackgroundTint
import cn.sleepystar.mycalendar.widget.widgetPanelColor
import org.junit.Assert.*
import org.junit.Test

class WidgetAppearanceTest {
    @Test fun transparencyAppliesToPanelAndCalendarTintsIncludingEndpoints() {
        val weekend = 0x224488ff
        assertEquals(255, widgetPanelColor(0) ushr 24)
        assertEquals(127, widgetPanelColor(50) ushr 24)
        assertEquals(0, widgetPanelColor(100) ushr 24)
        assertEquals(weekend, widgetBackgroundTint(weekend, 0))
        assertEquals(17, widgetBackgroundTint(weekend, 50) ushr 24)
        assertEquals(0x004488ff, widgetBackgroundTint(weekend, 100))
        assertEquals(widgetPanelColor(0), widgetPanelColor(-1))
        assertEquals(widgetPanelColor(100), widgetPanelColor(101))
    }
}
