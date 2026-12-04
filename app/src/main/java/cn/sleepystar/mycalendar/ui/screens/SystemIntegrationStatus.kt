package cn.sleepystar.mycalendar.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.AppSettings
import cn.sleepystar.mycalendar.data.model.EventSyncState
import cn.sleepystar.mycalendar.data.model.PermissionState
import cn.sleepystar.mycalendar.system.SystemCalendarChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SystemIntegrationStatus(app: CalendarAppContainer, settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choices by remember { mutableStateOf<List<SystemCalendarChoice>>(emptyList()) }
    var exact by remember { mutableStateOf(app.reminderScheduler.canScheduleExact()) }
    var notifications by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        exact = app.reminderScheduler.canScheduleExact()
        notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
        app.reminderScheduler.scheduleResync()
        refresh++
        scope.launch {
            app.settingsRepository.updateSystemCalendarPermission(if (app.systemCalendarDataSource.hasReadPermission()) cn.sleepystar.mycalendar.data.model.PermissionState.GRANTED else cn.sleepystar.mycalendar.data.model.PermissionState.DENIED)
            app.settingsRepository.updateNotificationPermission(if (notifications) cn.sleepystar.mycalendar.data.model.PermissionState.GRANTED else cn.sleepystar.mycalendar.data.model.PermissionState.DENIED)
        }
    }
    LaunchedEffect(refresh, settings.readSystemCalendarEnabled, settings.writeSystemCalendarEnabled) {
        val result = withContext(Dispatchers.IO) { app.systemCalendarDataSource.calendars() }
        choices = result.getOrDefault(emptyList()).filter { it.writable }
    }
    Text("当前通知权限：${if (notifications) "已开启" else "未开启"}；准时提醒：${if (exact) "已授权" else "未授权，可能延迟"}", style = MaterialTheme.typography.bodySmall)
    if (!exact && Build.VERSION.SDK_INT >= 31) OutlinedButton(onClick = {
        runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
            .onFailure { message = "请在系统设置的“闹钟和提醒”中授权此应用" }
    }) { Text("允许准时提醒") }
    if (!notifications) TextButton(onClick = {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }) { Text("打开系统通知设置") }
    if (settings.writeSystemCalendarEnabled) {
        if (choices.isEmpty()) Text("没有可写日历。请授予读写权限，并在系统日历中创建日历或添加账户。")
        else SimpleDropdown("新事件写入的日历", settings.selectedSystemCalendarId?.toString().orEmpty(),
            listOf("" to "请选择日历") + choices.map { it.id.toString() to "${it.name} · ${it.account}" }) { value ->
            scope.launch { app.settingsRepository.updateSelectedSystemCalendar(value.toLongOrNull()) }
        }
        Text("更换日历只影响尚未同步的事件；已有事件保留原日历。", style = MaterialTheme.typography.bodySmall)
        Button(onClick = {
            busy = true; message = null
            scope.launch {
                try {
                    app.calendarRepository.syncLocalEventsToSystemCalendar()
                    val failed = app.calendarRepository.getAllEvents().count { it.syncState == cn.sleepystar.mycalendar.data.model.EventSyncState.FAILED }
                    message = if (failed == 0) "同步已完成" else "$failed 项同步失败，请在事件详情查看原因"
                } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; message = e.message }
                finally { busy = false }
            }
        }, enabled = !busy && settings.selectedSystemCalendarId != null) { Text(if (busy) "同步中…" else "同步本地日程 / 重试失败项") }
    }
    message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}
