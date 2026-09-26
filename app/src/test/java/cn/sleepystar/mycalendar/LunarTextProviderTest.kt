package cn.sleepystar.mycalendar

import cn.sleepystar.mycalendar.data.provider.LunarTextProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LunarTextProviderTest {

    @Test
    fun `non month start shows day only`() {
        // 2026-05-01 为农历三月十五：只显示日期，无下划线
        val result = LunarTextProvider.lunarDisplay(LocalDate.of(2026, 5, 1))
        assertEquals("十五", result.text)
        assertFalse(result.isMonthStart)
    }

    @Test
    fun `month start shows month with box marker`() {
        // 2026-02-17 为农历正月初一：显示月份并标记方框
        val result = LunarTextProvider.lunarDisplay(LocalDate.of(2026, 2, 17))
        assertEquals("正月", result.text)
        assertTrue(result.isMonthStart)
    }

    @Test
    fun `leap month start shows leap month with box marker`() {
        // 2023-03-22 为农历闰二月初一：显示"闰二月"并标记方框
        val result = LunarTextProvider.lunarDisplay(LocalDate.of(2023, 3, 22))
        assertEquals("闰二月", result.text)
        assertTrue(result.isMonthStart)
    }

    @Test
    fun `day inside leap month shows day only`() {
        // 2023-03-23 为农历闰二月初二：只显示日期，无下划线
        val result = LunarTextProvider.lunarDisplay(LocalDate.of(2023, 3, 23))
        assertEquals("初二", result.text)
        assertFalse(result.isMonthStart)
    }
}
