package cn.sleepystar.mycalendar.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.HolidayType
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.data.provider.LunarTextProvider
import java.time.LocalDate
import java.time.temporal.WeekFields

@Composable
fun WeekHeader(showWeekNumber: Boolean, weekStartDay: WeekStartDay) {
    Row(modifier = Modifier.fillMaxWidth()) {
        if (showWeekNumber) Spacer(modifier = Modifier.width(32.dp))
        weekdayLabels(weekStartDay).forEach { label ->
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun weekNumberText(date: LocalDate, weekStartDay: WeekStartDay, showPrefix: Boolean): String {
    val firstDay = if (weekStartDay == WeekStartDay.MONDAY) java.time.DayOfWeek.MONDAY else java.time.DayOfWeek.SUNDAY
    val number = date.get(WeekFields.of(firstDay, 4).weekOfWeekBasedYear())
    return if (showPrefix) "W$number" else number.toString()
}

internal fun weekdayLabels(weekStartDay: WeekStartDay): List<String> = when (weekStartDay) {
    WeekStartDay.MONDAY -> listOf("一", "二", "三", "四", "五", "六", "日")
    WeekStartDay.SUNDAY -> listOf("日", "一", "二", "三", "四", "五", "六")
}

internal data class SummaryText(val text: String, val boxed: Boolean = false)

@Composable
internal fun rememberDaySummary(date: LocalDate, info: HolidayInfo?, showLunar: Boolean, showHoliday: Boolean): SummaryText =
    key(date, info, showLunar, showHoliday) {
        if (!showLunar || LunarTextProvider.cachedDisplay(date) != null) {
            daySummary(date, info, showLunar, showHoliday)
        } else {
            // A fast swipe can outrun prefetch. Never calculate an uncached lunar date on the UI thread.
            val summary by produceState(SummaryText("")) {
                value = withContext(Dispatchers.Default) { daySummary(date, info, showLunar, showHoliday) }
            }
            summary
        }
    }

internal fun daySummary(date: LocalDate, info: HolidayInfo?, showLunar: Boolean, showHoliday: Boolean): SummaryText {
    if (showHoliday && info != null) {
        // 优先级：放假/调休 > 传统节日 > 公历节日 > 节气（休/班徽标已在右上角，这里优先展示假期名称）
        if (info.holidayType != HolidayType.NONE) {
            info.holidayName?.takeIf { it.isNotBlank() }?.let { return SummaryText(it) }
        }
        info.traditionalFestivalText?.takeIf { it.isNotBlank() }?.let { return SummaryText(it) }
        info.gregorianFestivalText?.takeIf { it.isNotBlank() }?.let { return SummaryText(it) }
        info.solarTermText?.takeIf { it.isNotBlank() }?.let { return SummaryText(it) }
    }
    if (showLunar) {
        // 农历统一由本地算法生成：非月初仅日期，月初一显示月份并加方框
        val lunar = LunarTextProvider.lunarDisplay(date)
        return SummaryText(lunar.text, lunar.isMonthStart)
    }
    return SummaryText("")
}

internal fun dayBadge(info: HolidayInfo?, showHoliday: Boolean, showWorkday: Boolean): String? {
    if (info == null) return null
    return when {
        showHoliday && info.holidayType == HolidayType.HOLIDAY -> info.holidayLabel ?: "休"
        showWorkday && (info.holidayType == HolidayType.WORKDAY || info.workdayOverride) -> info.holidayLabel ?: "班"
        else -> null
    }
}

@Composable
internal fun CalendarEventCard(instance: CalendarEventInstance, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color(instance.colorArgb).copy(alpha = 0.14f)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = instance.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = if (instance.allDay) "全天" else "${instance.start.toLocalTime()} - ${instance.end.toLocalTime()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = instance.event.sourceLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SectionHeader(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}
