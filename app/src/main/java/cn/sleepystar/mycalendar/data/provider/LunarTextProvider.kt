package cn.sleepystar.mycalendar.data.provider

import com.nlf.calendar.Solar
import java.time.LocalDate

/**
 * 本地农历换算（离线查表 + 算法，依赖 cn.6tail:lunar），
 * 统一生成全日期范围的农历显示文本。
 *
 * 显示规则：非月初仅显示日期（如"十五"），
 * 农历月初一显示月份（如"三月"、"闰二月"）并加方框标记。
 */
object LunarTextProvider {

    /** 农历显示结果：text 为显示文本，isMonthStart 为是否农历月初一（需方框标记）。 */
    data class LunarDisplay(val text: String, val isMonthStart: Boolean)

    fun lunarDisplay(date: LocalDate): LunarDisplay {
        // fromYmdHms 按公历构造 Solar，再取 getLunar() 得到农历对象
        val lunar = Solar.fromYmdHms(date.year, date.monthValue, date.dayOfMonth, 0, 0, 0).getLunar()
        val isMonthStart = lunar.getDay() == 1
        // 月初一显示月份（getMonthInChinese() 对闰月已自带"闰"前缀，如"闰二"），其余只显示日期
        val text = if (isMonthStart) lunar.getMonthInChinese() + "月" else lunar.getDayInChinese()
        return LunarDisplay(text, isMonthStart)
    }
}
