package cn.sleepystar.mycalendar.data.provider

import com.nlf.calendar.Solar
import java.time.LocalDate

/**
 * 本地农历换算（离线查表 + 算法，依赖 cn.6tail:lunar），
 * 用于资产数据未覆盖日期时的农历兜底展示。
 *
 * 输出格式与 calendar_data_sample.json 的 lunar.displayText 保持一致，
 * 例如"三月十五"、"正月初一"、"闰二月初一"。
 */
object LunarTextProvider {
    fun lunarText(date: LocalDate): String {
        // fromYmdHms 按公历构造 Solar，再取 getLunar() 得到农历对象
        val lunar = Solar.fromYmdHms(date.year, date.monthValue, date.dayOfMonth, 0, 0, 0).getLunar()
        // getMonthInChinese() 对闰月已自带"闰"前缀（如"闰二"），无需再拼
        return lunar.getMonthInChinese() + "月" + lunar.getDayInChinese()
    }
}
