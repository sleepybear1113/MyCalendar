package cn.sleepystar.mycalendar.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.ui.viewmodel.*
import cn.sleepystar.mycalendar.util.displayEndDate
import cn.sleepystar.mycalendar.util.isLunar
import com.nlf.calendar.Solar
import java.time.LocalDate
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditEventScreen(app: CalendarAppContainer, eventId: Long?, selectedDate: LocalDate?, onBack: () -> Unit, onDone: (Long) -> Unit) {
    val vm = viewModel<EventEditorViewModel>(factory = simpleViewModelFactory { EventEditorViewModel(app, eventId, selectedDate) })
    val state by vm.state.collectAsStateWithLifecycle()
    val draft = state.draft
    if (!state.loaded || draft == null) {
        Scaffold(topBar = { CenterAlignedTopAppBar(title = { Text("编辑事件") }, navigationIcon = { TextButton(onClick = onBack) { Text("返回") } }) }) { padding ->
            Text(state.error ?: "正在加载…", Modifier.padding(padding).padding(16.dp))
        }
        return
    }
    if (draft.readOnly) {
        AlertDialog(onDismissRequest = onBack, title = { Text("此日历只读") }, text = { Text("请在设置中开启系统日历写入并确认此日历有编辑权限。") },
            confirmButton = { TextButton(onClick = onBack) { Text("返回") } })
        return
    }
    if (state.scope == null) {
        EventScopeDialog("修改重复事件", vm::chooseScope, onBack)
        state.error?.let { Text(it, Modifier.padding(24.dp)) }
        return
    }
    key(draft.id, state.scope) {
        EventEditorForm(draft, requireNotNull(state.scope), state, vm::save, onBack)
    }
    state.saved?.let { saved ->
        if (saved.warning == null) LaunchedEffect(saved.eventId) { onDone(saved.eventId) }
        else AlertDialog(onDismissRequest = { onDone(saved.eventId) }, title = { Text("事件已保存") },
            text = { Text(saved.warning) }, confirmButton = { TextButton(onClick = { onDone(saved.eventId) }) { Text("知道了") } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventEditorForm(draft: CalendarEvent, changeScope: EventChangeScope, state: EditorState,
    onSave: (EventFormInput) -> Unit, onBack: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(draft.title) }
    var description by rememberSaveable { mutableStateOf(draft.description) }
    var location by rememberSaveable { mutableStateOf(draft.location.orEmpty()) }
    var startDate by rememberSaveable { mutableStateOf(draft.start.toLocalDate().toString()) }
    var startTime by rememberSaveable { mutableStateOf(draft.start.toLocalTime().toString()) }
    var endDate by rememberSaveable { mutableStateOf((if (draft.allDay) displayEndDate(draft.start, draft.end, true) else draft.end.toLocalDate()).toString()) }
    var endTime by rememberSaveable { mutableStateOf(draft.end.toLocalTime().toString()) }
    var allDay by rememberSaveable { mutableStateOf(draft.allDay) }
    var kind by rememberSaveable { mutableStateOf(draft.kind) }
    var repeat by rememberSaveable { mutableStateOf(draft.repeatRule) }
    val hasSystemRule = !draft.systemRRule.isNullOrBlank() || !draft.systemRDate.isNullOrBlank()
    var preserveSystemRule by rememberSaveable { mutableStateOf(hasSystemRule) }
    var repeatDay by rememberSaveable { mutableStateOf((draft.repeatDay ?: draft.start.dayOfMonth).toString()) }
    var repeatUntil by rememberSaveable { mutableStateOf(draft.repeatUntil?.toString().orEmpty()) }
    var reminder by rememberSaveable { mutableStateOf(draft.reminderMinute?.toString().orEmpty()) }
    var reminderTime by rememberSaveable { mutableStateOf(draft.allDayReminderTime.toString()) }
    var inApp by rememberSaveable { mutableStateOf(draft.remindInApp) }
    var systemReminder by rememberSaveable { mutableStateOf(draft.remindSystemCalendar) }
    var color by rememberSaveable { mutableIntStateOf(draft.colorArgb) }
    var discard by remember { mutableStateOf(false) }
    val input = EventFormInput(title, description, location, startDate, startTime, endDate, endTime, allDay, kind,
        repeat, repeatDay, repeatUntil, reminder, reminderTime, inApp, systemReminder, color, preserveSystemRule)
    val initial = remember { input }
    val dirty = input != initial
    val leave = { if (!state.busy) { if (dirty) discard = true else onBack() } }
    BackHandler { leave() }
    Scaffold(topBar = {
        CenterAlignedTopAppBar(title = { Text(if (draft.id == 0L) "新建事件" else "编辑 · ${changeScope.label()}") },
            navigationIcon = { TextButton(onClick = leave, enabled = !state.busy) { Text("返回") } },
            actions = { TextButton(onClick = { onSave(input) }, enabled = !state.busy && state.saved == null) { Text(if (state.busy) "保存中…" else "保存") } })
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.error?.let { InfoBanner("无法保存", it) }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EventKind.entries.forEach { value ->
                    FilterChip(selected = kind == value, onClick = {
                        kind = value
                        if (value == EventKind.BIRTHDAY) { allDay = true; repeat = EventRepeatRule.YEARLY; reminder = "0"; preserveSystemRule = false }
                        if (value == EventKind.ANNIVERSARY) { repeat = EventRepeatRule.YEARLY; preserveSystemRule = false }
                    }, label = { Text(value.toDisplayText()) })
                }
            }
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("标题") }, singleLine = true)
            if (title.isNotBlank() && title != draft.title) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.history.filter { it.contains(title, true) && it != title }.take(5).forEach { suggestion ->
                        AssistChip(onClick = { title = suggestion }, label = { Text(suggestion) })
                    }
                }
            }
            ToggleRow("全天事件", allDay) { allDay = it }
            DatePickerField("开始日期", startDate) { startDate = it }
            if (!allDay) TimePickerField("开始时间", startTime) { startTime = it }
            DatePickerField(if (allDay) "结束日期（包含当天）" else "结束日期", endDate) { endDate = it }
            if (!allDay) TimePickerField("结束时间", endTime) { endTime = it }
            if (changeScope != EventChangeScope.THIS_OCCURRENCE) {
                SimpleDropdown("重复", if (preserveSystemRule) "SYSTEM" else repeat.name,
                    (if (hasSystemRule) listOf("SYSTEM" to "保留系统日历原规则") else emptyList()) + EventRepeatRule.entries.map { it.name to it.toDisplayText() }) {
                    preserveSystemRule = it == "SYSTEM"
                    if (it == "SYSTEM") return@SimpleDropdown
                    repeat = EventRepeatRule.valueOf(it)
                    repeatDay = if (repeat in setOf(EventRepeatRule.MONTHLY_FROM_END, EventRepeatRule.LUNAR_MONTHLY_FROM_END)) "1"
                        else if (repeat.isLunar()) com.nlf.calendar.Solar.fromYmd(draft.start.year, draft.start.monthValue, draft.start.dayOfMonth).lunar.day.toString()
                        else (startDate.toLocalDateOrNull()?.dayOfMonth ?: 1).toString()
                }
                if (!preserveSystemRule && repeat in setOf(EventRepeatRule.MONTHLY, EventRepeatRule.MONTHLY_FROM_END, EventRepeatRule.LUNAR_MONTHLY_DAY, EventRepeatRule.LUNAR_MONTHLY_FROM_END)) {
                    OutlinedTextField(repeatDay, { repeatDay = it }, Modifier.fillMaxWidth(), label = { Text("第 x 天（${if (repeat.isLunar()) "1–30" else "1–31"}）") }, singleLine = true)
                }
                if (!preserveSystemRule && repeat != EventRepeatRule.NONE) {
                    Text(if (repeat.isLunar()) "包含闰月；当月没有指定日期时跳过。" else "按固定月日计算；没有该日期的月份或年份跳过。", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(repeatUntil, { repeatUntil = it }, Modifier.fillMaxWidth(), label = { Text("重复截止日期（YYYY-MM-DD，留空为长期）") })
                }
            } else Text("此修改仅影响当前这一次。", style = MaterialTheme.typography.bodySmall)
            SettingsCard("提醒") {
                if (allDay) TimePickerField("当天提醒时刻", reminderTime) { reminderTime = it }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReminderChip("无", "", reminder) { reminder = it }
                    listOf(0, 5, 15, 30, 60, 1440).forEach { minutes ->
                        ReminderChip(if (minutes == 0) "到点" else if (minutes == 1440) "提前一天" else "$minutes 分", minutes.toString(), reminder) { reminder = it }
                    }
                }
                OutlinedTextField(reminder, { reminder = it }, Modifier.fillMaxWidth(), label = { Text("提前分钟数（留空不提醒）") }, singleLine = true)
                ToggleRow("应用通知提醒", inApp) { inApp = it }
                ToggleRow("系统日历提醒", systemReminder) { systemReminder = it }
                if (systemReminder && inApp) Text("两个渠道都开启可能收到两次提醒。", style = MaterialTheme.typography.bodySmall)
                Text("系统时钟可在保存后的详情页单独导出一次。", style = MaterialTheme.typography.bodySmall)
            }
            ColorPalettePicker("事件颜色", color) { color = it }
            OutlinedTextField(location, { location = it }, Modifier.fillMaxWidth(), label = { Text("地点") })
            OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("备注") }, minLines = 3)
            Button(onClick = { onSave(input) }, enabled = !state.busy && state.saved == null, modifier = Modifier.fillMaxWidth()) { Text(if (state.busy) "保存中…" else "保存") }
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("放弃未保存的修改？") },
        confirmButton = { TextButton(onClick = onBack) { Text("放弃修改") } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("继续编辑") } })
}
