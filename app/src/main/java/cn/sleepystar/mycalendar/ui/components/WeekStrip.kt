package cn.sleepystar.mycalendar.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.util.buildWeekBandLayout
import cn.sleepystar.mycalendar.util.dayKind
import java.time.LocalDate

@Composable
fun WeekStrip(
    weekDates: List<LocalDate>,
    selectedDate: LocalDate,
    instances: List<CalendarEventInstance>,
    holidayMap: Map<LocalDate, HolidayInfo>,
    showWeekNumber: Boolean,
    showWeekNumberPrefix: Boolean,
    weekStartDay: WeekStartDay,
    showLunar: Boolean,
    showHoliday: Boolean,
    showWorkday: Boolean,
    dateFontScale: Float,
    modifier: Modifier = Modifier,
    onDateClick: (LocalDate) -> Unit,
    onEventClick: (CalendarEventInstance) -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WeekHeader(showWeekNumber = showWeekNumber, weekStartDay = weekStartDay)
        Row(modifier = Modifier.fillMaxWidth()) {
            if (showWeekNumber) {
                Text(
                    text = weekNumberText(weekDates.first(), weekStartDay, showWeekNumberPrefix),
                    modifier = Modifier.width(32.dp).padding(top = 6.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                )
            }
            weekDates.forEach { date ->
                val info = holidayMap[date]
                Card(
                    modifier = Modifier.weight(1f).border(if (date == selectedDate) 2.dp else 0.dp, if (date == selectedDate) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp)).clickable { onDateClick(date) },
                    colors = CardDefaults.cardColors(containerColor = Color(dayKind(date, info, showHoliday, showWorkday).tintArgb).compositeOver(MaterialTheme.colorScheme.surface)),
                ) {
                    Column(modifier = Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = (14f * dateFontScale).sp),
                        )
                        val summary = rememberDaySummary(date, info, showLunar, showHoliday)
                        Text(
                            text = summary.text,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = if (summary.boxed) Modifier.border(0.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(2.dp)).padding(horizontal = 2.dp) else Modifier,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        dayBadge(info = info, showHoliday = showHoliday, showWorkday = showWorkday)?.let { badge ->
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (badge == "休") Color(0xFFD32F2F) else Color(0xFFED6C02),
                            )
                        }
                    }
                }
            }
        }

        if (instances.isEmpty()) {
            Text(text = "本周暂无日程", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }

        val layout = remember(weekDates, instances) { buildWeekBandLayout(weekDates, instances, maxVisibleLanes = 5) }
        WeekBandRows(
            weekDates = weekDates,
            layout = layout,
            showWeekNumber = showWeekNumber,
            maxVisibleLanes = 5,
            onEventClick = onEventClick,
        )
        layout.overflowCountByDate.forEach { (date, count) ->
            androidx.compose.material3.TextButton(onClick = { onDateClick(date) }) { Text("${date.dayOfMonth} 日还有 $count 项，点击查看") }
        }
    }
}
