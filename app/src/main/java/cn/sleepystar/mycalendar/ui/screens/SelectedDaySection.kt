package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.util.formatDateForUi
import java.time.LocalDate

internal fun LazyListScope.selectedDayItems(
    selectedDate: LocalDate,
    instances: List<CalendarEventInstance>,
    onOpenDetail: (CalendarEventInstance) -> Unit,
    onOpenEdit: () -> Unit,
) {
    item(key = "selected-day-header") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = formatDateForUi(selectedDate), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(text = "${instances.size} 条日程", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onOpenEdit) { Text("快速新建") }
        }
    }
    if (instances.isEmpty()) {
        item(key = "empty-day") {
            InfoBanner(title = "当天暂无日程", message = "点击快速新建可直接带入当前选中日期。")
        }
    } else {
        items(instances, key = { "event-${it.id}-${it.occurrenceDate}" }, contentType = { "event" }) { instance ->
            EventCard(instance = instance, onClick = { onOpenDetail(instance) })
        }
    }
}

@Composable
internal fun EventCard(instance: CalendarEventInstance, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color(instance.colorArgb).copy(alpha = 0.12f)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = instance.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(listOfNotNull(if (instance.allDay) "全天" else null, instance.event.kind.toDisplayText(), instance.event.sourceLabel).joinToString(" · "), style = MaterialTheme.typography.labelSmall)
            val lastDate = cn.sleepystar.mycalendar.util.displayEndDate(instance.start, instance.end, instance.allDay)
            Text(text = when {
                lastDate > instance.start.toLocalDate() -> if (instance.allDay) "${instance.start.toLocalDate()} 至 $lastDate · 跨天"
                    else "${instance.start.toLocalDate()} ${instance.start.toLocalTime()} 至 ${instance.end.toLocalDate()} ${instance.end.toLocalTime()} · 跨天"
                instance.allDay -> "全天事件"
                else -> "${instance.start.toLocalTime()} - ${instance.end.toLocalTime()}"
            }, style = MaterialTheme.typography.bodySmall)
            val summary = listOfNotNull(
                instance.event.location?.takeIf { it.isNotBlank() },
                instance.event.reminderMinute?.let { if (it == 0) "到点提醒" else "提前 $it 分钟" },
                instance.event.repeatRule.takeIf { it != EventRepeatRule.NONE }?.toDisplayText(),
            )
            if (summary.isNotEmpty()) {
                Text(text = summary.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
