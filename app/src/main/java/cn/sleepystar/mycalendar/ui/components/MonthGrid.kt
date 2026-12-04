package cn.sleepystar.mycalendar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.util.buildWeekBandLayout
import cn.sleepystar.mycalendar.util.dayKind
import java.time.LocalDate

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
    val density = LocalDensity.current
    val rowHeight = (96f * 0.8f * dateFontScale.coerceAtLeast(1f)).dp
    val headerHeight = maxOf(24.dp, with(density) { (24f * dateFontScale).sp.toDp() })
    val bandHeight = with(density) { CompactWeekBandLineHeight.toDp().coerceAtLeast(14.dp) } + 2.dp
    val overflowHeight = with(density) { MaterialTheme.typography.labelSmall.lineHeight.toDp() } + 2.dp
    val maxLanes = ((rowHeight - headerHeight) / bandHeight).toInt().coerceIn(0, 3)
    val lanesWithOverflow = ((rowHeight - headerHeight - overflowHeight) / bandHeight)
        .toInt().coerceIn(0, maxLanes)
    Column(modifier = modifier.fillMaxWidth()) {
        WeekHeader(showWeekNumber = showWeekNumber, weekStartDay = weekStartDay)
        grid.forEach { week ->
            val weekLayout = remember(week, monthInstances, maxLanes, lanesWithOverflow) {
                val layout = buildWeekBandLayout(week, monthInstances, maxVisibleLanes = maxLanes)
                // Reserve the bottom line only when needed, so +N never covers an event title.
                if (layout.overflowCountByDate.isNotEmpty() && lanesWithOverflow < maxLanes) {
                    buildWeekBandLayout(week, monthInstances, maxVisibleLanes = lanesWithOverflow)
                } else layout
            }
            Box(modifier = Modifier.fillMaxWidth().height(rowHeight)) {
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
                            cellHeight = rowHeight,
                            onDateClick = onDateClick,
                        )
                    }
                }
                if (weekLayout.visibleSegments.isNotEmpty()) {
                    Column(modifier = Modifier.padding(top = headerHeight)) {
                        WeekBandRows(
                            weekDates = week,
                            layout = weekLayout,
                            showWeekNumber = showWeekNumber,
                            maxVisibleLanes = maxLanes,
                            onEventClick = null,
                            compact = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RowScope.MonthDateCell(
    date: LocalDate,
    displayedMonth: LocalDate,
    selectedDate: LocalDate,
    info: HolidayInfo?,
    overflowCount: Int,
    showLunar: Boolean,
    showHoliday: Boolean,
    showWorkday: Boolean,
    dateFontScale: Float,
    cellHeight: Dp,
    onDateClick: (LocalDate) -> Unit,
) {
    val isSelected = date == selectedDate
    val summary = rememberDaySummary(date, info, showLunar, showHoliday)
    val isToday = date == LocalDate.now()
    val isCurrentMonth = date.month == displayedMonth.month && date.year == displayedMonth.year
    val baseBackground = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        isToday -> MaterialTheme.colorScheme.secondaryContainer
        !isCurrentMonth -> MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
        else -> MaterialTheme.colorScheme.surface
    }
    val background = Color(dayKind(date, info, showHoliday, showWorkday).tintArgb).compositeOver(baseBackground)
    val dividerColor = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Box(
        modifier = Modifier
            .weight(1f)
            .height(cellHeight)
            .background(background)
            .border(if (isToday) 1.dp else 0.5.dp, dividerColor)
            .semantics {
                selected = isSelected
                contentDescription = "$date，${dayKind(date, info, showHoliday, showWorkday).label}，${summary.text}"
            }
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
                Spacer(Modifier.weight(1f))
                Text(
                    text = "+$overflowCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
