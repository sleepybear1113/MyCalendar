package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.WidgetClickBehavior
import cn.sleepystar.mycalendar.data.model.WidgetInstanceConfig
import cn.sleepystar.mycalendar.data.model.WidgetViewMode
import java.time.LocalDate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import cn.sleepystar.mycalendar.widget.WidgetRenderer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetConfigScreen(
    app: CalendarAppContainer,
    widgetId: Int,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    var config by remember { mutableStateOf<WidgetInstanceConfig?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    LaunchedEffect(widgetId) {
        config = app.calendarRepository.getWidgetConfig(widgetId) ?: WidgetInstanceConfig(
            widgetId = widgetId,
            viewMode = WidgetViewMode.MONTH,
            sizePreset = "4x4",
            transparency = 24,
            showLunar = true,
            showHoliday = true,
            showWeekNumber = true,
            clickBehavior = WidgetClickBehavior.HOME,
            targetDate = null,
            accentColorArgb = 0xFF6750A4.toInt(),
            updatedAtEpochMillis = System.currentTimeMillis(),
        )
    }
    val current = config ?: return
    var followToday by rememberSaveable(widgetId) { mutableStateOf(current.displayedMonth == null) }
    var displayDate by rememberSaveable(widgetId) { mutableStateOf((current.displayedMonth ?: LocalDate.now()).toString()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var viewMode by rememberSaveable(widgetId) { mutableStateOf(current.viewMode) }
    var sizePreset by rememberSaveable(widgetId) { mutableStateOf(current.sizePreset) }
    var transparency by rememberSaveable(widgetId) { mutableStateOf(current.transparency.toFloat()) }
    var showLunar by rememberSaveable(widgetId) { mutableStateOf(current.showLunar) }
    var showHoliday by rememberSaveable(widgetId) { mutableStateOf(current.showHoliday) }
    var showWeekNumber by rememberSaveable(widgetId) { mutableStateOf(current.showWeekNumber) }
    var clickBehavior by rememberSaveable(widgetId) {
        mutableStateOf(current.clickBehavior)
    }
    var targetDateText by rememberSaveable(widgetId) { mutableStateOf((current.targetDate ?: LocalDate.now()).toString()) }
    var accentColor by rememberSaveable(widgetId) { mutableStateOf(current.accentColorArgb.toHex()) }
    var widgetFontScale by rememberSaveable(widgetId) { mutableStateOf(current.fontScale) }
    var widgetDateFontScale by rememberSaveable(widgetId) { mutableStateOf(current.dateFontScale) }
    Scaffold(topBar = { CenterAlignedTopAppBar(title = { Text("Widget 配置") }, navigationIcon = { TextButton(onClick = onBack) { Text("返回") } }) }) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            error?.let { InfoBanner("配置提示", it) }
            ToggleRow("显示日期跟随今天", followToday) { followToday = it }
            if (!followToday) DatePickerField("固定显示日期", displayDate) { displayDate = it }
            SimpleDropdown(label = "视图模式", value = viewMode.name, options = listOf("MONTH" to "月", "WEEK" to "周", "DAY" to "日"), onSelected = { viewMode = WidgetViewMode.valueOf(it) })
            SimpleDropdown(label = "尺寸预设", value = sizePreset, options = listOf("2x2" to "2x2", "4x2" to "4x2", "4x4" to "4x4", "5x4" to "5x4", "6x4" to "6x4"), onSelected = { sizePreset = it })
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("背景透明度：${transparency.toInt()}%", style = MaterialTheme.typography.bodyMedium)
                androidx.compose.material3.Slider(
                    value = transparency,
                    onValueChange = { transparency = it },
                    valueRange = 0f..100f,
                )
                Text(
                    text = "0% = 面板不透明，100% = 面板完全透明。文字、日程和日期分类底色始终保留。点击保存配置后应用到桌面。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ToggleRow(label = "显示农历", checked = showLunar) { showLunar = it }
            ToggleRow(label = "显示节假日文字", checked = showHoliday) { showHoliday = it }
            Text(
                text = "周末浅蓝、休假浅红、调休上班浅橙。休假与调休按已导入的数据显示，底色不受节假日文字开关影响。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ToggleRow(label = "显示周号", checked = showWeekNumber) { showWeekNumber = it }
            Text("Widget 字号：${"%.2f".format(widgetFontScale)}x", style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Slider(value = widgetFontScale, onValueChange = { widgetFontScale = it }, valueRange = 0.8f..1.4f, steps = 59)
            Text("Widget 日期字号：${"%.2f".format(widgetDateFontScale)}x", style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Slider(value = widgetDateFontScale, onValueChange = { widgetDateFontScale = it }, valueRange = 0.8f..1.4f, steps = 59)
            SimpleDropdown(label = "点击行为", value = clickBehavior.name, options = listOf("HOME" to "打开首页", "SPECIFIC_DATE" to "打开指定日期", "TODAY" to "打开今天"), onSelected = { clickBehavior = WidgetClickBehavior.valueOf(it) })
            Text(
                text = if (viewMode == WidgetViewMode.MONTH) "点击日期始终打开该日；点击月份标题按此行为打开。翻月不改变此处设置的目标日期；点击“今天”恢复跟随今天。" else "点击日程条目始终进入事件详情；点击其他区域按此行为打开。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (clickBehavior == WidgetClickBehavior.SPECIFIC_DATE) {
                DatePickerField(label = "目标日期", value = targetDateText) { targetDateText = it }
            }
            ColorPalettePicker(
                label = "Widget 强调色",
                selectedColor = accentColor.toColorIntOrNull() ?: current.accentColorArgb,
                onSelected = { accentColor = it.toHex() },
            )
            HexColorField(label = "强调色", value = accentColor, onChanged = { accentColor = it })
            Button(onClick = {
                if ((!followToday && displayDate.toLocalDateOrNull() == null) || (clickBehavior == WidgetClickBehavior.SPECIFIC_DATE && targetDateText.toLocalDateOrNull() == null)) {
                    error = "请输入合法日期"
                    return@Button
                }
                busy = true
                scope.launch {
                    try {
                    app.calendarRepository.upsertWidgetConfig(
                        current.copy(
                            viewMode = viewMode,
                            sizePreset = sizePreset,
                            transparency = transparency.toInt().coerceIn(0, 100),
                            showLunar = showLunar,
                            showHoliday = showHoliday,
                            showWeekNumber = showWeekNumber,
                            clickBehavior = clickBehavior,
                            targetDate = targetDateText.toLocalDateOrNull(),
                            displayedMonth = if (followToday) null else displayDate.toLocalDateOrNull(),
                            accentColorArgb = accentColor.toColorIntOrNull() ?: current.accentColorArgb,
                            fontScale = widgetFontScale.toHundredthScale(),
                            dateFontScale = widgetDateFontScale.toHundredthScale(),
                            updatedAtEpochMillis = System.currentTimeMillis(),
                        ), notifyWidgets = false,
                    )
                    withTimeout(7_500) { WidgetRenderer.updateConfigured(context, app, widgetId) }
                    onDone()
                    } catch (e: TimeoutCancellationException) {
                        error = "配置已保存，但桌面更新超时，请再次点击保存配置重试"
                    } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; error = e.message ?: "配置保存或桌面更新失败，请重试" }
                    finally { busy = false }
                }
            }, modifier = Modifier.fillMaxWidth(), enabled = !busy && widgetId > 0) { Text(if (busy) "保存中…" else "保存配置") }
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回") }
        }
    }
}
