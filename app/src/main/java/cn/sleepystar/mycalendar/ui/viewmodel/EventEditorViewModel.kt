package cn.sleepystar.mycalendar.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.data.repository.SaveOutcome
import cn.sleepystar.mycalendar.system.loadSeriesForEdit
import cn.sleepystar.mycalendar.util.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class EditorState(val loaded: Boolean = false, val draft: CalendarEvent? = null,
    val scope: EventChangeScope? = null, val busy: Boolean = false, val error: String? = null,
    val saved: SaveOutcome? = null, val history: List<String> = emptyList())

class EventEditorViewModel(private val app: CalendarAppContainer, private val id: Long?, private val date: LocalDate?) : ViewModel() {
    val state = MutableStateFlow(EditorState())
    private var original: CalendarEvent? = null
    init {
        viewModelScope.launch {
            try {
                original = id?.let { app.calendarRepository.getEvent(it) ?: error("事件已不存在，请返回刷新") }
                val now = LocalDateTime.now().withSecond(0).withNano(0)
                val start = if (date == null || date == now.toLocalDate()) now.plusMinutes((30 - now.minute % 30).toLong())
                    else date.atTime(9, 0)
                val draft = original ?: CalendarEvent(0, "", "", null, start, start.plusHours(1), false,
                    0xFF6750A4.toInt(), EventKind.NORMAL, EventRepeatRule.NONE, EventSourceType.LOCAL, false, null, 15,
                    excludedDates = emptySet(), createdAtEpochMillis = System.currentTimeMillis(), updatedAtEpochMillis = System.currentTimeMillis())
                state.value = EditorState(loaded = true, draft = draft,
                    scope = if (original?.isRepeating == true) null else EventChangeScope.ALL,
                    history = app.calendarRepository.getAllEvents().map { it.title }.distinct())
            } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; state.value = EditorState(loaded = true, error = e.message) }
        }
    }
    fun chooseScope(scope: EventChangeScope) = viewModelScope.launch {
        val source = original ?: return@launch
        try {
            val target = date ?: source.start.toLocalDate()
            val draft = if (source.sourceType != EventSourceType.LOCAL && scope != EventChangeScope.THIS_OCCURRENCE) {
                val master = withContext(Dispatchers.IO) { app.systemCalendarDataSource.loadSeriesForEdit(source) }
                if (scope == EventChangeScope.ALL) master else source.copy(systemRRule = master.systemRRule,
                    systemRDate = master.systemRDate, excludedDates = master.excludedDates)
            } else if (source.sourceType == EventSourceType.LOCAL && scope != EventChangeScope.ALL) {
                val start = occurrenceStart(source, target)
                source.copy(start = start, end = occurrenceEnd(source, start))
            } else source
            state.value = state.value.copy(draft = draft, scope = scope, error = null)
        } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; state.value = state.value.copy(error = e.message) }
    }
    fun save(input: EventFormInput) {
        if (state.value.busy || state.value.saved != null) return
        val draft = state.value.draft ?: return
        val scope = state.value.scope ?: return
        state.value = state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                val parsed = input.toEvent(draft, scope)
                val result = app.calendarRepository.saveChange(parsed, scope, date ?: original?.start?.toLocalDate())
                val settings = app.settingsRepository.getCurrent()
                val warning = buildList {
                    result.warning?.let(::add)
                    if (parsed.remindInApp && parsed.reminderMinute != null) {
                        if (!settings.notificationsEnabled) add("应用通知提醒尚未开启，可在设置中开启。")
                        else if (!app.reminderScheduler.canScheduleExact()) add("未授予准时提醒权限，目前使用可能延迟的提醒。")
                        if (nextReminder(parsed, LocalDateTime.now()) == null) add("提醒时间已过，本次不会补发。")
                    }
                }.joinToString("\n").ifBlank { null }
                state.value = state.value.copy(busy = false, saved = result.copy(warning = warning))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                state.value = state.value.copy(busy = false, error = e.message ?: "保存失败，请重试")
            }
        }
    }
}

data class EventFormInput(
    val title: String, val description: String, val location: String,
    val startDate: String, val startTime: String, val endDate: String, val endTime: String,
    val allDay: Boolean, val kind: EventKind, val repeat: EventRepeatRule, val repeatDay: String,
    val repeatUntil: String, val reminder: String, val reminderTime: String,
    val inApp: Boolean, val systemReminder: Boolean, val color: Int,
    val preserveSystemRule: Boolean = false,
) {
    fun toEvent(original: CalendarEvent, scope: EventChangeScope): CalendarEvent {
        require(title.isNotBlank()) { "请填写标题" }
        val first = runCatching { LocalDate.parse(startDate) }.getOrElse { error("开始日期不合法") }
        val last = runCatching { LocalDate.parse(endDate) }.getOrElse { error("结束日期不合法") }
        val start = if (allDay) first.atStartOfDay() else first.atTime(runCatching { LocalTime.parse(startTime) }.getOrElse { error("开始时间不合法") })
        val end = if (allDay) last.plusDays(1).atStartOfDay() else last.atTime(runCatching { LocalTime.parse(endTime) }.getOrElse { error("结束时间不合法") })
        require(end > start) { "结束日期或时间必须晚于开始；全天事件可选择同一天" }
        val minutes = if (reminder.isBlank()) null else reminder.toIntOrNull()?.takeIf { it in 0..5_256_000 } ?: error("提醒分钟数应为非负整数，最多提前 10 年")
        val effectiveRule = if (scope == EventChangeScope.THIS_OCCURRENCE) EventRepeatRule.NONE else repeat
        val day = if (effectiveRule in setOf(EventRepeatRule.MONTHLY, EventRepeatRule.MONTHLY_FROM_END, EventRepeatRule.LUNAR_MONTHLY_DAY, EventRepeatRule.LUNAR_MONTHLY_FROM_END)) {
            repeatDay.toIntOrNull()?.takeIf { it in 1..if (effectiveRule.isLunar()) 30 else 31 } ?: error("重复日号不合法")
        } else null
        val until = if (repeatUntil.isBlank()) null else runCatching { LocalDate.parse(repeatUntil) }.getOrElse { error("重复截止日期不合法") }
        require(until == null || until >= first) { "重复截止日期不能早于开始日期" }
        val time = runCatching { LocalTime.parse(reminderTime) }.getOrElse { error("全天提醒时间不合法") }
        return original.copy(title = title.trim(), description = description.trim(), location = location.trim().ifBlank { null },
            start = start, end = end, allDay = allDay, kind = kind, repeatRule = effectiveRule,
            repeatDay = day, repeatUntil = until, reminderMinute = minutes, allDayReminderTime = time,
            remindInApp = inApp, remindSystemCalendar = systemReminder, remindSystemClock = false, colorArgb = color,
            systemRRule = if (preserveSystemRule && scope != EventChangeScope.THIS_OCCURRENCE) original.systemRRule else null,
            systemRDate = if (preserveSystemRule && scope != EventChangeScope.THIS_OCCURRENCE) original.systemRDate else null)
    }
}
