package cn.sleepystar.mycalendar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.util.*
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map

@Composable
fun DayTimeline(
    selectedDate: LocalDate, instances: List<CalendarEventInstance>,
    holidayMap: Map<LocalDate, HolidayInfo>, showLunar: Boolean, showHoliday: Boolean, showWorkday: Boolean,
    modifier: Modifier = Modifier, onEventClick: (CalendarEventInstance) -> Unit,
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(selectedDate) { while (true) { now = LocalDateTime.now(); delay(30_000) } }
    val beginning = selectedDate.atStartOfDay()
    val ending = selectedDate.plusDays(1).atStartOfDay()
    val clipped = remember(instances, selectedDate) {
        placeOverlappingEvents(instances.filter { !it.allDay }.map {
            it.copy(start = maxOf(it.start, beginning), end = minOf(it.end, ending))
        }.filter { it.end > it.start })
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val info = holidayMap[selectedDate]
        val summary = rememberDaySummary(selectedDate, info, showLunar, showHoliday)
        val kind = dayKind(selectedDate, info, showHoliday, showWorkday)
        Text("${summary.text} · ${kind.label}", style = MaterialTheme.typography.bodyMedium)
        instances.filter { it.allDay }.forEach {
            CalendarEventCard(it, Modifier.fillMaxWidth()) { onEventClick(it) }
        }
        Text("时间轴", style = MaterialTheme.typography.titleSmall)
        BoxWithConstraints(Modifier.fillMaxWidth().height(1536.dp).clipToBounds()
            .background(Color(kind.tintArgb).compositeOver(MaterialTheme.colorScheme.surface))) {
            val gutter = 58.dp
            val contentWidth = (maxWidth - gutter).coerceAtLeast(1.dp)
            val lineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            Canvas(Modifier.fillMaxSize()) {
                repeat(25) { hour ->
                    val y = hour * 64.dp.toPx()
                    drawLine(lineColor, androidx.compose.ui.geometry.Offset(gutter.toPx(), y), androidx.compose.ui.geometry.Offset(size.width, y))
                }
                if (selectedDate == now.toLocalDate()) {
                    val y = (now.hour * 60 + now.minute) * 64.dp.toPx() / 60f
                    drawLine(Color.Red, androidx.compose.ui.geometry.Offset(gutter.toPx(), y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = 2.dp.toPx())
                }
            }
            repeat(24) { hour ->
                Text("%02d:00".format(hour), Modifier.offset(y = (hour * 64).dp).width(gutter),
                    style = MaterialTheme.typography.labelSmall)
            }
            clipped.forEach { placement ->
                val instance = placement.instance
                val top = Duration.between(beginning, instance.start).toMinutes() * 64f / 60f
                val height = (Duration.between(instance.start, instance.end).seconds * 64f / 3600f).coerceAtLeast(2f)
                val width = contentWidth / placement.laneCount
                Box(Modifier.offset(x = gutter + width * placement.laneIndex, y = top.dp)
                    .width((width - 2.dp).coerceAtLeast(1.dp)).height(height.dp).clipToBounds()
                    .background(Color(instance.colorArgb).copy(alpha = 0.28f))
                    .semantics { contentDescription = "${instance.title}，${instance.start.toLocalTime()} 至 ${instance.end.toLocalTime()}" }
                    .clickable { onEventClick(instance) }.padding(3.dp)) {
                    Text(instance.title, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                }
            }
        }
        // Compact rows also make very short/overcrowded timeline blocks reachable.
        if (clipped.isNotEmpty()) {
            Text("当天日程", style = MaterialTheme.typography.titleSmall)
            instances.filter { !it.allDay }.forEach { CalendarEventCard(it, Modifier.fillMaxWidth()) { onEventClick(it) } }
        }
    }
}
