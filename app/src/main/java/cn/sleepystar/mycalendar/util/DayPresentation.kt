package cn.sleepystar.mycalendar.util

import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.HolidayType
import java.time.LocalDate

enum class DayKind(val label: String, val tintArgb: Int) {
    WORKDAY("工作日", 0x00000000), WEEKEND("周末", 0x243B82F6),
    HOLIDAY("休假", 0x24EF4444), ADJUSTED_WORKDAY("调休上班", 0x38F59E0B),
}

fun dayKind(date: LocalDate, info: HolidayInfo?, showHoliday: Boolean = true, showWorkday: Boolean = true): DayKind = when {
    showWorkday && (info?.holidayType == HolidayType.WORKDAY || info?.workdayOverride == true) -> DayKind.ADJUSTED_WORKDAY
    showHoliday && info?.holidayType == HolidayType.HOLIDAY -> DayKind.HOLIDAY
    date.dayOfWeek.value >= 6 -> DayKind.WEEKEND
    else -> DayKind.WORKDAY
}
