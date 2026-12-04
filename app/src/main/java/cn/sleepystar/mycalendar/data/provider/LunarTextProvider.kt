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

    data class DateDetails(val display: LunarDisplay, val traditionalFestival: String?, val gregorianFestival: String?, val solarTerm: String?)
    private val cache = object : LinkedHashMap<LocalDate, DateDetails>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LocalDate, DateDetails>?): Boolean = size > 512
    }

    fun lunarDisplay(date: LocalDate): LunarDisplay = dateDetails(date).display

    fun cachedDisplay(date: LocalDate): LunarDisplay? = synchronized(cache) { cache[date]?.display }

    fun dateDetails(date: LocalDate): DateDetails {
        synchronized(cache) { cache[date] }?.let { return it }
        // Do not hold the cache lock during astronomy calculations: background prefetch must not block UI reads.
        // fromYmdHms 按公历构造 Solar，再取 getLunar() 得到农历对象
        val solar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth)
        val lunar = solar.lunar
        val isMonthStart = lunar.getDay() == 1
        // 月初一显示月份（getMonthInChinese() 对闰月已自带"闰"前缀，如"闰二"），其余只显示日期
        val text = if (isMonthStart) lunar.getMonthInChinese() + "月" else lunar.getDayInChinese()
        val details = DateDetails(LunarDisplay(text, isMonthStart), lunar.festivals.firstOrNull(),
            solar.festivals.firstOrNull(), lunar.jieQi.takeIf { it.isNotBlank() })
        synchronized(cache) { cache[date] = details }
        return details
    }
}
