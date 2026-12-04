package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.provider.HolidayPreview
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
internal fun HolidaySettingsCard(app: CalendarAppContainer) {
    val sources by app.holidayRepository.sources.collectAsStateWithLifecycle(initialValue = emptyList())
    var address by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf(LocalDate.now().year.toString()) }
    var preview by remember { mutableStateOf<HolidayPreview?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var showAll by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    SettingsCard("节假日与调休数据") {
        Text("蓝色：普通周末 · 红色：休假 · 橙色：调休上班。调休上班优先于周末；工作日保持普通底色。", style = MaterialTheme.typography.bodySmall)
        Text("数据由第三方整理，导入后离线使用。多个来源重叠时，以最近导入的来源为准。", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(year, { year = it }, label = { Text("年度") }, singleLine = true, enabled = !busy)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { address = "https://raw.githubusercontent.com/NateScarlet/holiday-cn/master/$year.json"; preview = null }, enabled = !busy && year.toIntOrNull() in 1900..2200) { Text("holiday-cn") }
            OutlinedButton(onClick = { address = "https://timor.tech/api/holiday/year/$year/"; preview = null }, enabled = !busy && year.toIntOrNull() in 1900..2200) { Text("提莫 API") }
        }
        OutlinedTextField(address, { address = it; preview = null }, Modifier.fillMaxWidth(), label = { Text("HTTPS API / JSON 地址") }, enabled = !busy)
        Text("也支持项目约定的 MyCalendar JSON 格式。应用只请求此地址，不上传日程。", style = MaterialTheme.typography.bodySmall)
        Button(onClick = {
            busy = true; message = null; preview = null
            scope.launch {
                try { preview = app.holidayRepository.preview(address) }
                catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; message = e.message ?: "读取失败，已有数据不变" }
                finally { busy = false }
            }
        }, enabled = !busy && address.isNotBlank()) { Text(if (busy) "处理中…" else "读取并预览") }
        preview?.let { data ->
            val holidays = data.days.count { it.isOffDay }
            Text("${data.format}：${data.days.first().date} 至 ${data.days.last().date}\n休假 $holidays 天，调休上班 ${data.days.size - holidays} 天")
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = if (showAll) 280.dp else 140.dp)) {
                items(if (showAll) data.days.size else minOf(5, data.days.size)) { index ->
                    val day = data.days[index]
                    Text("${day.date} · ${day.name} · ${if (day.isOffDay) "休" else "班"}", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (data.days.size > 5) TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "收起预览" else "查看全部 ${data.days.size} 条") }
            Button(onClick = {
                busy = true
                scope.launch {
                    try { app.holidayRepository.import(data); message = "已导入 ${data.days.size} 条日期标记"; preview = null }
                    catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; message = e.message ?: "导入失败" }
                    finally { busy = false }
                }
            }, enabled = !busy) { Text("导入 / 更新此来源") }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        sources.forEach { source ->
            HorizontalDivider()
            Text("${source.name} · ${source.dayCount} 条", style = MaterialTheme.typography.titleSmall)
            Text(source.url, style = MaterialTheme.typography.bodySmall)
            Text("覆盖记录：${source.firstDate} 至 ${source.lastDate}", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { address = source.url; preview = null }, enabled = !busy) { Text("载入此地址") }
                TextButton(onClick = { deleting = source.url }, enabled = !busy) { Text("删除此来源数据") }
            }
        }
    }
    deleting?.let { url ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("删除此来源的导入数据？") },
            text = { Text("将移除该来源的休假、调休标记和底色。个人日程与普通周末底色保留。\n$url") },
            confirmButton = { TextButton(onClick = {
                deleting = null; busy = true
                scope.launch {
                    try { app.holidayRepository.deleteSource(url); message = "已删除此来源数据" }
                    catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; message = e.message ?: "删除失败" }
                    finally { busy = false }
                }
            }) { Text("删除") } }, dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } })
    }
}
