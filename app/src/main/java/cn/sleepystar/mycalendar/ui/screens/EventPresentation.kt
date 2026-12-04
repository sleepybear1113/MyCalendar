package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.data.model.EventSyncState
import cn.sleepystar.mycalendar.data.model.PermissionState
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
internal fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, modifier = Modifier.widthIn(max = 240.dp), overflow = TextOverflow.Ellipsis)
    }
}

internal fun String.toLocalDateOrNull(): LocalDate? = runCatching { if (isBlank()) null else LocalDate.parse(this.trim()) }.getOrNull()
internal fun String.toColorIntOrNull(): Int? = trim()
    .takeIf { it.matches(Regex("#[0-9a-fA-F]{8}")) }
    ?.substring(1)
    ?.toLongOrNull(16)
    ?.toInt()
internal fun Int.toHex(): String = String.format("#%08X", this)
internal fun Float.toHundredthScale(): Float = (kotlin.math.round(this * 100f) / 100f).coerceIn(0.8f, 1.4f)
internal fun EventKind.toDisplayText(): String = when (this) {
    EventKind.NORMAL -> "普通事件"
    EventKind.BIRTHDAY -> "生日"
    EventKind.ANNIVERSARY -> "纪念日"
    EventKind.HOLIDAY -> "节日 / 假期"
}

internal fun EventRepeatRule.toDisplayText(): String = when (this) {
    EventRepeatRule.NONE -> "不重复"
    EventRepeatRule.DAILY -> "每天"
    EventRepeatRule.WEEKLY -> "每周"
    EventRepeatRule.MONTHLY -> "每月第 x 天"
    EventRepeatRule.MONTHLY_FROM_END -> "每月倒数第 x 天"
    EventRepeatRule.YEARLY -> "每年（固定月日）"
    EventRepeatRule.LUNAR_MONTHLY -> "每农历月（同一农历日）"
    EventRepeatRule.LUNAR_MONTHLY_DAY -> "每农历月第 x 天"
    EventRepeatRule.LUNAR_MONTHLY_FROM_END -> "每农历月倒数第 x 天"
}

internal fun PermissionState.toPermissionStatusText(granted: String, denied: String): String = when (this) {
    PermissionState.GRANTED -> granted
    PermissionState.DENIED -> denied
    PermissionState.UNKNOWN -> "尚未确认，将在打开开关时展示说明"
}

internal fun CalendarEvent.toSyncStatusText(): String = when (syncState) {
    cn.sleepystar.mycalendar.data.model.EventSyncState.LOCAL_ONLY -> "仅本地"
    cn.sleepystar.mycalendar.data.model.EventSyncState.PENDING -> "本地已保存，待同步"
    cn.sleepystar.mycalendar.data.model.EventSyncState.FAILED -> "本地已保存；同步失败：${syncError.orEmpty()}"
    cn.sleepystar.mycalendar.data.model.EventSyncState.SYNCED -> if (syncThroughDate != null) "已同步具体日期至 $syncThroughDate" else "已同步系统日历"
}

internal fun formatDurationForUi(start: LocalDateTime, end: LocalDateTime, allDay: Boolean): String {
    if (allDay) {
        val days = java.time.temporal.ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate()).coerceAtLeast(1)
        return "$days 天"
    }
    return "${Duration.between(start, end).toMinutes().coerceAtLeast(0)} 分钟"
}

