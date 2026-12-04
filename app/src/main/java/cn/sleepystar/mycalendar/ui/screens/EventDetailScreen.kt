package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.reminder.ClockExporter
import cn.sleepystar.mycalendar.util.*
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailScreen(app: CalendarAppContainer, eventId: Long, occurrenceDate: LocalDate?, onBack: () -> Unit, onEdit: (Long, LocalDate?) -> Unit) {
    val events by app.calendarRepository.eventsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val event = events.firstOrNull { it.id == eventId }
    var lastEvent by remember(eventId) { mutableStateOf<CalendarEvent?>(null) }
    LaunchedEffect(event) { if (event != null) lastEvent = event }
    var showDelete by remember { mutableStateOf(false) }
    var deleteScope by remember { mutableStateOf<EventChangeScope?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var exportClock by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        CenterAlignedTopAppBar(title = { Text("事件详情") },
            navigationIcon = { TextButton(onClick = onBack, enabled = !busy) { Text("返回") } },
            actions = { if (event?.canEdit == true) TextButton(onClick = { onEdit(eventId, occurrenceDate) }, enabled = !busy) { Text("编辑") } })
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val current = event ?: lastEvent
            if (current == null) { Text("未找到事件，可能已删除或需要刷新系统日历。"); return@Column }
            val occurrence = occurrenceDate ?: current.start.toLocalDate()
            val instance = expandEventsForRange(listOf(current), occurrence, occurrence).firstOrNull { it.occurrenceDate == occurrence }
            val start = instance?.start ?: current.start
            val end = instance?.end ?: current.end
            Text(current.title, style = MaterialTheme.typography.headlineSmall)
            Text(current.sourceLabel)
            error?.let { InfoBanner("操作未完成", it) }
            if (current.readOnly) InfoBanner("只读日历", "请确认该日历允许编辑，并在设置中开启读写权限。")
            SettingsCard("时间与提醒") {
                DetailRow("时间", if (current.allDay) "${start.toLocalDate()} 至 ${displayEndDate(start, end, true)} · 全天" else "${formatDateTimeForUi(start, false)} 至 ${formatDateTimeForUi(end, false)}")
                DetailRow("时长", formatDurationForUi(start, end, current.allDay))
                DetailRow("提醒", reminderText(current.reminderMinute))
                if (current.allDay) DetailRow("提醒时刻", current.allDayReminderTime.toString())
                DetailRow("渠道", listOfNotNull(if (current.remindInApp) "应用通知" else null, if (current.remindSystemCalendar) "系统日历" else null).joinToString("、").ifBlank { "无" })
                if (current.reminderMinute != null) {
                    OutlinedButton(onClick = { exportClock = true }, enabled = !busy) { Text("导出这一次到系统时钟") }
                }
            }
            SettingsCard("详细信息") {
                DetailRow("类型", current.kind.toDisplayText())
                DetailRow("重复", if (current.systemRRule != null || current.systemRDate != null) "系统日历规则" else current.repeatRule.toDisplayText() + (current.repeatDay?.let { " · 第 $it 天" } ?: ""))
                current.repeatUntil?.let { DetailRow("重复截止", it.toString()) }
                DetailRow("同步状态", current.toSyncStatusText())
                DetailRow("地点", current.location ?: "未填写")
                Text("备注", style = MaterialTheme.typography.labelLarge)
                Text(current.description.ifBlank { "暂无备注" })
            }
            if (event?.canDelete == true) Button(onClick = { showDelete = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "处理中…" else "删除事件") }
        }
    }
    if (showDelete && event != null) {
        if (event.isRepeating) EventScopeDialog("删除重复事件", { deleteScope = it; showDelete = false }, { showDelete = false })
        else AlertDialog(onDismissRequest = { showDelete = false }, title = { Text("删除此事件？") }, text = { Text("已同步的事件也会从系统日历删除。") },
            confirmButton = { TextButton(onClick = { deleteScope = EventChangeScope.ALL; showDelete = false }) { Text("删除") } },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("取消") } })
    }
    LaunchedEffect(deleteScope) {
        val selectedScope = deleteScope ?: return@LaunchedEffect
        busy = true
        try {
            val receipt = app.calendarRepository.deleteChange(eventId, selectedScope, occurrenceDate ?: event?.start?.toLocalDate())
            if (receipt.snapshots.isNotEmpty()) {
                val response = snackbar.showSnackbar(receipt.warning ?: "已删除 · ${selectedScope.label()}", "撤销", withDismissAction = true)
                if (response == SnackbarResult.ActionPerformed) app.calendarRepository.undoDelete(receipt) else onBack()
            } else onBack()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            error = e.message ?: "删除失败"
        } finally { busy = false; deleteScope = null }
    }
    if (exportClock && event != null) AlertDialog(onDismissRequest = { exportClock = false },
        title = { Text("导出一次性闹钟") }, text = { Text("仅支持未来 24 小时内的提醒。创建后由系统时钟管理，修改或删除本日程不会撤销这个闹钟。") },
        confirmButton = { TextButton(onClick = {
            exportClock = false
            ClockExporter.export(context, event, occurrenceDate ?: event.start.toLocalDate())
                .onFailure { error = it.message ?: "没有可用的系统时钟应用" }
        }) { Text("打开系统时钟") } }, dismissButton = { TextButton(onClick = { exportClock = false }) { Text("取消") } })
}
