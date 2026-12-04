package cn.sleepystar.mycalendar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.util.WeekBandLayout
import java.time.LocalDate

internal val CompactWeekBandLineHeight = 14.sp

@Composable
internal fun WeekBandRows(
    weekDates: List<LocalDate>,
    layout: WeekBandLayout,
    showWeekNumber: Boolean,
    maxVisibleLanes: Int,
    onEventClick: ((CalendarEventInstance) -> Unit)?,
    compact: Boolean = false,
) {
    val textStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Normal,
        lineHeight = if (compact) CompactWeekBandLineHeight else MaterialTheme.typography.labelSmall.lineHeight,
    )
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
                        .padding(end = 1.dp, top = 1.dp, bottom = 1.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(14.dp)
                                .background(Color(segment.instance.colorArgb).copy(alpha = 0.92f)),
                        )
                        if (segment.continuesBefore) {
                            Text("‹", style = textStyle, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text(
                            text = segment.instance.title,
                            modifier = Modifier.weight(1f).padding(start = 1.dp).clipToBounds(),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            style = textStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (segment.continuesAfter) {
                            Text("›", style = textStyle, color = MaterialTheme.colorScheme.onSurface)
                        }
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
