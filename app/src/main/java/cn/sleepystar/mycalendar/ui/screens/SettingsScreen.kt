package cn.sleepystar.mycalendar.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.AppFontStyle
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.data.model.PermissionState
import cn.sleepystar.mycalendar.data.model.ThemeMode
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.data.model.WidgetInstanceConfig
import cn.sleepystar.mycalendar.ui.components.PermissionRationaleSheet
import cn.sleepystar.mycalendar.ui.viewmodel.SettingsViewModel
import cn.sleepystar.mycalendar.ui.viewmodel.simpleViewModelFactory
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    app: CalendarAppContainer,
    onBack: () -> Unit,
    onOpenWidgetConfig: (Int) -> Unit,
) {
    val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<SettingsViewModel>(factory = simpleViewModelFactory { SettingsViewModel(app) })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentSettings = state.settings
    val scope = rememberCoroutineScope()
    var widgetConfigs by remember { mutableStateOf<List<WidgetInstanceConfig>>(emptyList()) }
    var showWidgetPicker by remember { mutableStateOf(false) }
    val showCalendarPermissionSheet = remember { mutableStateOf(false) }
    val showWriteCalendarPermissionSheet = remember { mutableStateOf(false) }
    val showNotificationPermissionSheet = remember { mutableStateOf(false) }
    val calendarPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.setSystemCalendarPermission(if (granted) PermissionState.GRANTED else PermissionState.DENIED)
        viewModel.setReadSystemCalendarEnabled(granted)
        showCalendarPermissionSheet.value = false
    }
    val calendarWritePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        val canRead = permissions[Manifest.permission.READ_CALENDAR] == true
        val canWrite = permissions[Manifest.permission.WRITE_CALENDAR] == true
        viewModel.setSystemCalendarPermission(if (canRead) PermissionState.GRANTED else PermissionState.DENIED)
        if (canRead) viewModel.setReadSystemCalendarEnabled(true)
        viewModel.setWriteSystemCalendarEnabled(canWrite)
        showWriteCalendarPermissionSheet.value = false
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.setNotificationPermission(if (granted) PermissionState.GRANTED else PermissionState.DENIED)
        viewModel.setNotificationsEnabled(granted)
        showNotificationPermissionSheet.value = false
    }

    Scaffold(topBar = { CenterAlignedTopAppBar(title = { Text("设置") }, navigationIcon = { TextButton(onClick = onBack) { Text("返回") } }) }) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                SettingsCard(title = "主题与视图") {
                    SimpleDropdown(label = "主题模式", value = currentSettings.themeMode.name, options = listOf("SYSTEM" to "跟随系统", "LIGHT" to "浅色", "DARK" to "深色"), onSelected = { viewModel.setThemeMode(ThemeMode.valueOf(it)) })
                    SimpleDropdown(label = "默认首页视图", value = currentSettings.defaultHomeViewMode.name, options = listOf("MONTH" to "月", "WEEK" to "周", "DAY" to "日"), onSelected = { viewModel.setDefaultHomeViewMode(HomeViewMode.valueOf(it)) })
                    SimpleDropdown(label = "每周起始日", value = currentSettings.weekStartDay.name, options = listOf("MONDAY" to "周一", "SUNDAY" to "周日"), onSelected = { viewModel.setWeekStartDay(WeekStartDay.valueOf(it)) })
                    ToggleRow(label = "显示周号", checked = currentSettings.showWeekNumber) { viewModel.setShowWeekNumber(it) }
                    if (currentSettings.showWeekNumber) {
                        ToggleRow(label = "周号显示 W 前缀", checked = currentSettings.showWeekNumberPrefix) { viewModel.setShowWeekNumberPrefix(it) }
                    }
                }
            }
            item {
                SettingsCard(title = "日期信息") {
                    ToggleRow(label = "显示农历", checked = currentSettings.showLunar) { viewModel.setShowLunar(it) }
                    ToggleRow(label = "显示节假日", checked = currentSettings.showHoliday) { viewModel.setShowHoliday(it) }
                    ToggleRow(label = "显示调休 / 工作日", checked = currentSettings.showWorkday) { viewModel.setShowWorkday(it) }
                }
            }
            item { HolidaySettingsCard(app) }
            item {
                SettingsCard(title = "颜色与字号") {
                    ColorPalettePicker(label = "主题主色", selectedColor = currentSettings.themePrimaryArgb, onSelected = viewModel::setThemePrimary)
                    HexColorField(label = "主题主色", value = currentSettings.themePrimaryArgb.toHex()) { viewModel.setThemePrimary(it.toColorIntOrNull() ?: currentSettings.themePrimaryArgb) }
                    ColorPalettePicker(label = "容器背景色", selectedColor = currentSettings.surfaceContainerArgb, onSelected = viewModel::setSurfaceContainer)
                    HexColorField(label = "容器背景色", value = currentSettings.surfaceContainerArgb.toHex()) { viewModel.setSurfaceContainer(it.toColorIntOrNull() ?: currentSettings.surfaceContainerArgb) }
                    ColorPalettePicker(label = "选中态色", selectedColor = currentSettings.selectedCellArgb, onSelected = viewModel::setSelectedCell)
                    HexColorField(label = "选中态色", value = currentSettings.selectedCellArgb.toHex()) { viewModel.setSelectedCell(it.toColorIntOrNull() ?: currentSettings.selectedCellArgb) }
                    ColorPalettePicker(label = "强调色", selectedColor = currentSettings.accentArgb, onSelected = viewModel::setAccent)
                    HexColorField(label = "强调色", value = currentSettings.accentArgb.toHex()) { viewModel.setAccent(it.toColorIntOrNull() ?: currentSettings.accentArgb) }
                    ColorPalettePicker(label = "系统日历默认色", selectedColor = currentSettings.systemCalendarColorArgb, onSelected = viewModel::setSystemCalendarColor)
                    HexColorField(label = "系统日历默认色", value = currentSettings.systemCalendarColorArgb.toHex()) { viewModel.setSystemCalendarColor(it.toColorIntOrNull() ?: currentSettings.systemCalendarColorArgb) }
                    ColorPalettePicker(label = "第三方日历默认色", selectedColor = currentSettings.thirdPartyCalendarColorArgb, onSelected = viewModel::setThirdPartyCalendarColor)
                    HexColorField(label = "第三方日历默认色", value = currentSettings.thirdPartyCalendarColorArgb.toHex()) { viewModel.setThirdPartyCalendarColor(it.toColorIntOrNull() ?: currentSettings.thirdPartyCalendarColorArgb) }
                    Text(text = "全局字号：${"%.2f".format(currentSettings.fontScale)}x", style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Slider(value = currentSettings.fontScale, onValueChange = viewModel::setFontScale, valueRange = 0.8f..1.4f, steps = 59)
                    Text(text = "日期字号：${"%.2f".format(currentSettings.dateFontScale)}x", style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Slider(value = currentSettings.dateFontScale, onValueChange = viewModel::setDateFontScale, valueRange = 0.8f..1.4f, steps = 59)
                    SimpleDropdown(
                        label = "字体样式（中文会自动使用系统回退字体）",
                        value = currentSettings.fontStyle.name,
                        options = listOf("SYSTEM" to "跟随系统", "SANS_SERIF" to "无衬线", "SERIF" to "衬线", "MONOSPACE" to "等宽"),
                        onSelected = { viewModel.setFontStyle(AppFontStyle.valueOf(it)) },
                    )
                }
            }
            item {
                SettingsCard(title = "系统联动") {
                    SystemIntegrationStatus(app, currentSettings)
                    ToggleRow(label = "读取系统日历", checked = currentSettings.readSystemCalendarEnabled) { checked ->
                        if (checked) showCalendarPermissionSheet.value = true else viewModel.setReadSystemCalendarEnabled(false)
                    }
                    Text(
                        text = "读取系统日历权限：${currentSettings.systemCalendarPermission.toPermissionStatusText(granted = "权限已授予，系统事件会参与展示", denied = "权限已拒绝，重新开启时会先展示说明")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ToggleRow(label = "通知提醒", checked = currentSettings.notificationsEnabled) { checked ->
                        if (checked) showNotificationPermissionSheet.value = true else viewModel.setNotificationsEnabled(false)
                    }
                    Text(
                        text = "通知权限：${currentSettings.notificationPermission.toPermissionStatusText(granted = "权限已授予，带提醒事件会尝试调度通知", denied = "权限已拒绝，带提醒事件仍可保存但不会发送通知")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("写入系统日历", fontWeight = FontWeight.SemiBold)
                            Text(
                                if (currentSettings.writeSystemCalendarEnabled) "已开启：新增、编辑和删除会同步到系统日历。" else "开启后可将本地日程同步到系统日历，并编辑或删除系统日程。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = currentSettings.writeSystemCalendarEnabled, onCheckedChange = { checked ->
                            if (checked) showWriteCalendarPermissionSheet.value = true else viewModel.setWriteSystemCalendarEnabled(false)
                        })
                    }
                }
            }
            item {
                SettingsCard(title = "Widget") {
                    Text(text = "每个 Widget 实例可独立配置尺寸、透明度、点击行为与显示项。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = {
                        scope.launch {
                            widgetConfigs = app.calendarRepository.getAllWidgetConfigs().filter { it.widgetId != 0 }
                            when (widgetConfigs.size) {
                                0 -> showWidgetPicker = true
                                1 -> onOpenWidgetConfig(widgetConfigs.first().widgetId)
                                else -> showWidgetPicker = true
                            }
                        }
                    }) { Text(if (widgetConfigs.size > 1) "选择要配置的 Widget" else "打开 Widget 配置") }
                }
            }
        }
    }

    if (showWidgetPicker) {
        ModalBottomSheet(onDismissRequest = { showWidgetPicker = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("选择 Widget", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (widgetConfigs.isEmpty()) Text("请先在桌面长按空白区域，添加 MyCalendar 小组件。添加后可在这里配置。")
                widgetConfigs.forEach { config ->
                    OutlinedButton(
                        onClick = {
                            showWidgetPicker = false
                            onOpenWidgetConfig(config.widgetId)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Widget #${config.widgetId} · ${config.viewMode.name} · ${config.sizePreset}")
                    }
                }
            }
        }
    }

    PermissionRationaleSheet(
        visible = showCalendarPermissionSheet.value,
        title = "需要读取系统日历权限",
        reason = "用于在首页和日程列表中展示系统日历事件。",
        impact = "如果不授权，系统日历事件会从展示中隐藏。",
        onConfirm = {
            calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
        },
        onCancel = {
            viewModel.setSystemCalendarPermission(PermissionState.DENIED)
            viewModel.setReadSystemCalendarEnabled(false)
            showCalendarPermissionSheet.value = false
        },
    )

    PermissionRationaleSheet(
        visible = showWriteCalendarPermissionSheet.value,
        title = "需要读写系统日历权限",
        reason = "用于把新增日程加入系统日历，并在应用内编辑或删除已有系统日程。",
        impact = "如果不授权，日程仍会保存在本地，但不会写入、修改或删除系统日历内容。",
        confirmText = "授权并开启",
        onConfirm = {
            calendarWritePermissionLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        },
        onCancel = {
            viewModel.setWriteSystemCalendarEnabled(false)
            showWriteCalendarPermissionSheet.value = false
        },
    )

    PermissionRationaleSheet(
        visible = showNotificationPermissionSheet.value,
        title = "需要通知权限",
        reason = "用于按时发送提醒通知。",
        impact = "如果不授权，带提醒事件仍可保存，但不会触发真实通知。",
        onConfirm = {
            if (Build.VERSION.SDK_INT >= 33) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.setNotificationPermission(PermissionState.GRANTED)
                viewModel.setNotificationsEnabled(true)
                showNotificationPermissionSheet.value = false
            }
        },
        onCancel = {
            viewModel.setNotificationPermission(PermissionState.DENIED)
            viewModel.setNotificationsEnabled(false)
            showNotificationPermissionSheet.value = false
        },
    )
}
