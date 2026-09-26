package cn.sleepystar.mycalendar

import cn.sleepystar.mycalendar.data.provider.LunarTextProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class LunarTextProviderTest {

    @Test
    fun `sample asset dates match expected lunar text`() {
        // 与 calendar_data_sample.json 中的 lunar.displayText 保持一致
        assertEquals("三月十五", LunarTextProvider.lunarText(LocalDate.of(2026, 5, 1)))
        assertEquals("三月十九", LunarTextProvider.lunarText(LocalDate.of(2026, 5, 5)))
        assertEquals("三月廿四", LunarTextProvider.lunarText(LocalDate.of(2026, 5, 10)))
    }

    @Test
    fun `chinese new year 2026`() {
        assertEquals("正月初一", LunarTextProvider.lunarText(LocalDate.of(2026, 2, 17)))
    }

    @Test
    fun `leap month 2023`() {
        // 2023 年闰二月，闰二月初一为公历 2023-03-22
        assertEquals("闰二月初一", LunarTextProvider.lunarText(LocalDate.of(2023, 3, 22)))
    }
}
