package cn.sleepystar.mycalendar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.HolidayType
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.data.provider.LunarTextProvider
import cn.sleepystar.mycalendar.util.WeekBandLayout
import cn.sleepystar.mycalendar.util.TimelinePlacement
import cn.sleepystar.mycalendar.util.buildWeekBandLayout
import cn.sleepystar.mycalendar.util.formatDateForUi
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.WeekFields
import kotlin.math.max

@Composable
fun MonthGrid(
    grid: List<List<LocalDate>>,
    displayedMonth: LocalDate,
    selectedDate: LocalDate,
    monthInstances: List<CalendarEventInstance>,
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
) {
    Column(modifier = modifier.fillMaxWidth()) {
        WeekHeader(showWeekNumber = showWeekNumber, weekStartDay = weekStartDay)
        grid.forEach { week ->
            val weekLayout = buildWeekBandLayout(
                weekDates = week,
                instances = monthInstances,
                maxVisibleLanes = 3,
            )
            Box(modifier = Modifier.fillMaxWidth().height(84.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    if (showWeekNumber) {
                        Text(
                            text = weekNumberText(week.first(), weekStartDay, showWeekNumberPrefix),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(32.dp).padding(top = 6.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        )
                    }
                    week.forEach { date ->
                        MonthDateCell(
                            date = date,
                            displayedMonth = displayedMonth,
                            selectedDate = selectedDate,
                            info = holidayMap[date],
                            overflowCount = weekLayout.overflowCountByDate[date] ?: 0,
                            showLunar = showLunar,
                            showHoliday = showHoliday,
                            showWorkday = showWorkday,
                            dateFontScale = dateFontScale,
                            onDateClick = onDateClick,
                        )
                    }
                }
                if (weekLayout.visibleSegments.isNotEmpty()) {
                    Column(modifier = Modifier.padding(top = max(18f, dateFontScale * 18f).dp)) {
                        WeekBandRows(
                            weekDates = week,
                            layout = weekLayout,
                            showWeekNumber = showWeekNumber,
                            maxVisibleLanes = 3,
                            onEventClick = null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.MonthDateCell(
    date: LocalDate,
    displayedMonth: LocalDate,
    selectedDate: LocalDate,
    info: HolidayInfo?,
    overflowCount: Int,
    showLunar: Boolean,
    showHoliday: Boolean,
    showWorkday: Boolean,
    dateFontScale: Float,
    onDateClick: (LocalDate) -> Unit,
) {
    val isSelected = date == selectedDate
    val isToday = date == LocalDate.now()
    val isCurrentMonth = date.month == displayedMonth.month && date.year == displayedMonth.year
    val background = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        isToday -> MaterialTheme.colorScheme.secondaryContainer
        !isCurrentMonth -> MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
        else -> MaterialTheme.colorScheme.surface
    }
    val dividerColor = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Box(
        modifier = Modifier
            .weight(1f)
            .height(84.dp)
            .background(background)
            .border(if (isToday) 1.dp else 0.5.dp, dividerColor)
            .clickable { onDateClick(date) },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = (14f * dateFontScale).sp,
                    ),
                    color = if (isCurrentMonth) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                )
                val summary = daySummary(date = date, info = info, showLunar = showLunar, showHoliday = showHoliday)
                Box(
                    modifier = Modifier.weight(1f).padding(start = 2.dp).clipToBounds(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = summary.text,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = if (summary.boxed) Modifier.border(0.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(2.dp)).padding(horizontal = 2.dp) else Modifier,
                        maxLines = 1,
                        softWrap = false,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                dayBadge(info = info, showHoliday = showHoliday, showWorkday = showWorkday)?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (it == "休") Color(0xFFD32F2F) else Color(0xFFED6C02),
                    )
                }
            }
            if (overflowCount > 0) {
                Text(
                    text = "+$overflowCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun WeekHeader(showWeekNumber: Boolean, weekStartDay: WeekStartDay) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

@Composable
fun WeekStrip(
    weekDates: List<LocalDate>,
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    modifier = Modifier.weight(1f).clickable { onDateClick(date) },
                    colors = CardDefaults.cardColors(containerColor = if (date == LocalDate.now()) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = (14f * dateFontScale).sp),
                        )
                        val summary = daySummary(date = date, info = info, showLunar = showLunar, showHoliday = showHoliday)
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

        WeekBandRows(
            weekDates = weekDates,
            layout = buildWeekBandLayout(weekDates = weekDates, instances = instances, maxVisibleLanes = 3),
            showWeekNumber = false,
            maxVisibleLanes = 3,
            onEventClick = onEventClick,
        )
    }
}

private fun weekNumberText(date: LocalDate, weekStartDay: WeekStartDay, showPrefix: Boolean): String {
    val firstDay = if (weekStartDay == WeekStartDay.MONDAY) java.time.DayOfWeek.MONDAY else java.time.DayOfWeek.SUNDAY
    val number = date.get(WeekFields.of(firstDay, 4).weekOfWeekBasedYear())
    return if (showPrefix) "W$number" else number.toString()
}

@Composable
private fun WeekBandRows(
    weekDates: List<LocalDate>,
    layout: WeekBandLayout,
    showWeekNumber: Boolean,
    maxVisibleLanes: Int,
    onEventClick: ((CalendarEventInstance) -> Unit)?,
) {
    repeat(maxVisibleLanes) { laneIndex ->
        val laneSegments = layout.visibleSegments.filter { it.laneIndex == laneIndex }
        if (laneSegments.isEmpty()) return@repeat
        Row(modifier = Modifier.fillMaxWidth()) {
            if (showWeekNumber) Spacer(modifier = Modifier.width(32.dp))
            var cursor = 0
            laneSegments.sortedBy { it.startIndex }.forEach { segment ->
                if (segment.startIndex > cursor) {
                    Spacer(modifier = Modifier.weight((segment.startIndex - cursor).toFloat()))
                }
                val span = (segment.endIndex - segment.startIndex + 1).coerceAtLeast(1)
                Box(
                    modifier = Modifier
                        .weight(span.toFloat())
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(segment.instance.colorArgb).copy(alpha = 0.22f))
                        .let { base ->
                            if (onEventClick != null) base.clickable { onEventClick(segment.instance) } else base
                        }
                        .padding(end = 2.dp, top = 1.dp, bottom = 1.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(14.dp)
                                .background(Color(segment.instance.colorArgb).copy(alpha = 0.92f)),
                        )
                        Text(
                            text = segment.instance.title,
                            modifier = Modifier.weight(1f).padding(start = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                            color = Color(segment.instance.colorArgb),
                        )
                    }
                }
                cursor = segment.endIndex + 1
            }
            if (cursor < weekDates.size) {
                Spacer(modifier = Modifier.weight((weekDates.size - cursor).toFloat()))
            }
        }
    }
}

@Composable
fun DayTimeline(
    selectedDate: LocalDate,
    instances: List<CalendarEventInstance>,
    placements: List<TimelinePlacement>,
    holidayMap: Map<LocalDate, HolidayInfo>,
    showLunar: Boolean,
    showHoliday: Boolean,
    modifier: Modifier = Modifier,
    onEventClick: (CalendarEventInstance) -> Unit,
) {
    val allDayEvents = instances.filter { it.allDay }
    val timedPlacements = placements.filter { !it.instance.allDay }
    val currentTimeLineVisible = selectedDate == LocalDate.now()
    val currentTimeY = if (currentTimeLineVisible) {
        val now = LocalDateTime.now()
        ((now.hour * 60 + now.minute) / (24f * 60f))
    } else null

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val summary = daySummary(date = selectedDate, info = holidayMap[selectedDate], showLunar = showLunar, showHoliday = showHoliday)
        Text(
            text = summary.text.ifBlank { formatDateForUi(selectedDate) },
            style = MaterialTheme.typography.bodyMedium,
            modifier = if (summary.boxed) Modifier.border(0.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(2.dp)).padding(horizontal = 3.dp) else Modifier,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (allDayEvents.isNotEmpty()) {
            SectionHeader("全天事件")
            allDayEvents.forEach { event ->
                CalendarEventCard(instance = event, modifier = Modifier.fillMaxWidth(), onClick = { onEventClick(event) })
            }
        }
        SectionHeader("时间轴")
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                repeat(24) { hour ->
                    Row(modifier = Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(text = String.format("%02d:00", hour), modifier = Modifier.width(54.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider(modifier = Modifier.weight(1f).padding(top = 12.dp))
                    }
                }
            }
            timedPlacements.forEach { placement ->
                val instance = placement.instance
                val topMinutes = instance.start.hour * 60 + instance.start.minute
                val heightMinutes = max(30, java.time.Duration.between(instance.start, instance.end).toMinutes().toInt())
                val topDp = (topMinutes / 2f).dp
                val heightDp = max(48, heightMinutes / 2).dp
                CalendarEventCard(
                    instance = instance,
                    modifier = Modifier
                        .padding(start = (70 + placement.laneIndex * 18).dp)
                        .offset(y = topDp)
                        .height(heightDp)
                        .fillMaxWidth(),
                    onClick = { onEventClick(instance) },
                )
            }
            if (currentTimeLineVisible && currentTimeY != null) {
                Canvas(modifier = Modifier.fillMaxWidth().height(1536.dp)) {
                    val y = size.height * currentTimeY
                    drawLine(color = Color.Red, start = androidx.compose.ui.geometry.Offset(0f, y), end = androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = 4f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

private fun weekdayLabels(weekStartDay: WeekStartDay): List<String> = when (weekStartDay) {
    WeekStartDay.MONDAY -> listOf("一", "二", "三", "四", "五", "六", "日")
    WeekStartDay.SUNDAY -> listOf("日", "一", "二", "三", "四", "五", "六")
}

private data class SummaryText(val text: String, val boxed: Boolean = false)

private fun daySummary(date: LocalDate, info: HolidayInfo?, showLunar: Boolean, showHoliday: Boolean): SummaryText {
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

private fun dayBadge(info: HolidayInfo?, showHoliday: Boolean, showWorkday: Boolean): String? {
    if (info == null) return null
    return when {
        showHoliday && info.holidayType == HolidayType.HOLIDAY -> info.holidayLabel ?: "休"
        showWorkday && (info.holidayType == HolidayType.WORKDAY || info.workdayOverride) -> info.holidayLabel ?: "班"
        else -> null
    }
}

@Composable
private fun CalendarEventCard(instance: CalendarEventInstance, modifier: Modifier = Modifier, onClick: () -> Unit) {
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
private fun SectionHeader(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PermissionRationaleSheet(
    visible: Boolean,
    title: String,
    reason: String,
    impact: String,
    confirmText: String = "继续授权",
    cancelText: String = "暂不授权",
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    if (!visible) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(text = reason, style = MaterialTheme.typography.bodyMedium)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp))) {
                Text(text = impact, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text(cancelText) }
                Button(onClick = onConfirm, modifier = Modifier.weight(1f)) { Text(confirmText) }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}



