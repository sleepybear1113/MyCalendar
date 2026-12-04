package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.ui.viewmodel.AgendaGroupUi
import cn.sleepystar.mycalendar.ui.viewmodel.AgendaViewModel
import cn.sleepystar.mycalendar.ui.viewmodel.simpleViewModelFactory
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaScreen(
    app: CalendarAppContainer,
    onBack: () -> Unit,
    onOpenDetail: (Long, LocalDate?) -> Unit,
    onOpenEdit: (Long?, LocalDate?) -> Unit,
) {
    val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<AgendaViewModel>(factory = simpleViewModelFactory { AgendaViewModel(app) })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var startDateText by rememberSaveable { mutableStateOf("") }
    var endDateText by rememberSaveable { mutableStateOf("") }
    var sourceFilter by rememberSaveable { mutableStateOf("ALL") }
    var kindFilter by rememberSaveable { mutableStateOf("ALL") }
    var colorFilter by rememberSaveable { mutableStateOf("") }
    val startDate = startDateText.toLocalDateOrNull()
    val endDate = endDateText.toLocalDateOrNull()
    val rangeError = when {
        startDateText.isNotBlank() && startDate == null -> "开始日期格式应为 YYYY-MM-DD"
        endDateText.isNotBlank() && endDate == null -> "结束日期格式应为 YYYY-MM-DD"
        startDate != null && endDate != null && endDate < startDate -> "结束日期不能早于开始日期"
        else -> null
    }
    val colorError = colorFilter.isNotBlank() && colorFilter.toColorIntOrNull() == null

    LaunchedEffect(query) { viewModel.updateQuery(query) }
    LaunchedEffect(startDateText, endDateText) {
        if (rangeError == null) viewModel.updateDateRange(startDate, endDate)
    }
    LaunchedEffect(sourceFilter) { viewModel.updateSourceFilter(sourceFilter) }
    LaunchedEffect(kindFilter) { viewModel.updateKindFilter(kindFilter) }
    LaunchedEffect(colorFilter) { if (!colorError) viewModel.updateColorFilter(colorFilter.toColorIntOrNull()) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("日程列表") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                actions = {
                    TextButton(onClick = { onOpenEdit(null, LocalDate.now()) }) { Text("新增") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), label = { Text("搜索标题 / 地点 / 备注") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(value = startDateText, onValueChange = { startDateText = it }, modifier = Modifier.weight(1f), label = { Text("开始日期") }, placeholder = { Text("2026-05-11") })
                        OutlinedTextField(value = endDateText, onValueChange = { endDateText = it }, modifier = Modifier.weight(1f), label = { Text("结束日期") }, placeholder = { Text("2026-05-31") })
                    }
                    Text(rangeError ?: "日期留空时默认查询最近一年至未来一年；跨天日程会在每天显示。",
                        color = if (rangeError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SimpleDropdown(label = "来源", value = sourceFilter, options = listOf("ALL" to "全部", "LOCAL" to "本地", "SYSTEM" to "系统"), modifier = Modifier.weight(1f)) { sourceFilter = it }
                        SimpleDropdown(label = "类型", value = kindFilter, options = listOf("ALL" to "全部", "ALL_DAY" to "全天", "NORMAL" to "普通", "BIRTHDAY" to "生日", "ANNIVERSARY" to "纪念日", "HOLIDAY" to "节日"), modifier = Modifier.weight(1f)) { kindFilter = it }
                    }
                    ColorPalettePicker(
                        label = "颜色筛选",
                        selectedColor = colorFilter.toColorIntOrNull() ?: 0,
                        onSelected = { colorFilter = it.toHex() },
                    )
                    OutlinedTextField(value = colorFilter, onValueChange = { colorFilter = it }, modifier = Modifier.fillMaxWidth(), isError = colorError, label = { Text("颜色筛选（#AARRGGBB，留空表示全部）") })
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "当前结果：${state.totalCount} 条", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            query = ""
                            startDateText = ""
                            endDateText = ""
                            sourceFilter = "ALL"
                            kindFilter = "ALL"
                            colorFilter = ""
                            viewModel.resetFilters()
                        }) {
                            Text("重置筛选")
                        }
                    }
                }
            }
            if (rangeError != null || colorError) {
                item { InfoBanner("请检查筛选条件", rangeError ?: "颜色格式应为 #AARRGGBB") }
            } else if (state.groups.isEmpty()) {
                item { InfoBanner(title = "未找到相关日程", message = "可以尝试放宽日期范围、清空搜索词或重置筛选。") }
            } else {
                items(state.groups) { group ->
                    AgendaGroupCard(group = group, onOpenDetail = onOpenDetail, onOpenEdit = onOpenEdit)
                }
            }
        }
    }
}

@Composable
internal fun AgendaGroupCard(group: AgendaGroupUi, onOpenDetail: (Long, LocalDate?) -> Unit, onOpenEdit: (Long?, LocalDate?) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(group.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(group.weekLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { onOpenEdit(null, group.date) }) { Text("新建") }
            }
            group.items.forEach { instance ->
                EventCard(instance = instance, onClick = { onOpenDetail(instance.id, instance.occurrenceDate) })
            }
        }
    }
}
