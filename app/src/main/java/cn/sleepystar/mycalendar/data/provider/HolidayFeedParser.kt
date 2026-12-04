package cn.sleepystar.mycalendar.data.provider

import java.time.LocalDate
import org.json.JSONObject

data class ImportedHoliday(val date: LocalDate, val name: String, val isOffDay: Boolean)
data class HolidayPreview(val url: String, val format: String, val days: List<ImportedHoliday>)

/** Only documented schemas are accepted. Malformed/empty feeds never replace cached data. */
object HolidayFeedParser {
    fun parse(url: String, json: String): HolidayPreview {
        val root = JSONObject(json)
        val days = mutableListOf<ImportedHoliday>()
        val format: String
        if (root.has("days")) {
            format = if (root.has("range")) "MyCalendar JSON" else "holiday-cn"
            val items = root.getJSONArray("days")
            for (i in 0 until items.length()) {
                val row = items.getJSONObject(i)
                val date = LocalDate.parse(row.getString("date"))
                if (row.has("isOffDay")) {
                    days += ImportedHoliday(date, row.getString("name"), row.getBoolean("isOffDay"))
                } else {
                    val holiday = row.getJSONObject("holiday")
                    when (holiday.getString("type").lowercase()) {
                        "holiday" -> days += ImportedHoliday(date, holiday.optString("name", "休假"), true)
                        "workday" -> days += ImportedHoliday(date, holiday.optString("name", "调休上班"), false)
                        "none" -> Unit
                        else -> error("未知的节假日类型")
                    }
                }
            }
        } else if (root.has("holiday")) {
            format = "Timor"
            require(root.getInt("code") == 0) { "节假日服务返回了错误" }
            val items = root.getJSONObject("holiday")
            items.keys().forEach { key ->
                val row = items.getJSONObject(key)
                val dateText = row.optString("date").takeIf { it.isNotBlank() }
                    ?: key.takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
                    ?: error("数据缺少完整日期，请使用年度接口")
                days += ImportedHoliday(LocalDate.parse(dateText), row.getString("name"), row.getBoolean("holiday"))
            }
        } else error("不支持此数据格式：请选择 holiday-cn、Timor 年度接口或 MyCalendar JSON")
        require(days.isNotEmpty()) { "接口没有返回有效的休假或调休日期，未覆盖已有数据" }
        require(days.size <= 10_000) { "日期记录过多，请分年度导入" }
        require(days.all { it.date.year in 1900..2200 && it.name.length <= 100 }) { "日期年份或名称超出支持范围" }
        require(days.distinctBy { it.date }.size == days.size) { "接口包含重复日期，请修正数据源" }
        return HolidayPreview(url, format, days.sortedBy { it.date })
    }
}
