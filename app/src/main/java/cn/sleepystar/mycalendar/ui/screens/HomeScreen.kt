package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.ui.viewmodel.HomeViewModel
import cn.sleepystar.mycalendar.ui.viewmodel.simpleViewModelFactory
import cn.sleepystar.mycalendar.util.monthLabel
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    app: CalendarAppContainer,
    initialSelectedDate: LocalDate? = null,
    onOpenAgenda: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWidgetConfig: (Int) -> Unit,
    onOpenDetail: (Long, LocalDate?) -> Unit,
    onOpenEdit: (Long?, LocalDate?) -> Unit,
) {
    val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<HomeViewModel>(factory = simpleViewModelFactory { HomeViewModel(app) })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigationDate by viewModel.navigationDate.collectAsStateWithLifecycle()
    val syncMessage by app.calendarRepository.syncMessage.collectAsStateWithLifecycle()
    val snackHost = remember { SnackbarHostState() }
    var showJumpMonthSheet by rememberSaveable { mutableStateOf(false) }
    var showYearPicker by rememberSaveable { mutableStateOf(false) }
    var pickerYear by rememberSaveable { mutableStateOf(YearMonth.now().year) }

    LaunchedEffect(initialSelectedDate) {
        initialSelectedDate?.let(viewModel::setSelectedDate)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackHost) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = monthLabel(navigationDate),
                        modifier = Modifier.clickable {
                            pickerYear = navigationDate.year
                            showYearPicker = false
                            showJumpMonthSheet = true
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    TextButton(onClick = viewModel::goToday) { Text("今天") }
                },
                actions = {
                    TextButton(onClick = onOpenAgenda) { Text("日程") }
                    TextButton(onClick = onOpenSettings) { Text("设置") }
                    TextButton(onClick = { onOpenEdit(null, navigationDate) }) { Text("新增") }
                },
            )
        },
    ) { padding ->
        HomeCalendarBody(
            state = state, syncMessage = syncMessage, modifier = Modifier.padding(padding), navigationDate = navigationDate,
            onDateChange = viewModel::setSelectedDate, onModeChange = viewModel::setViewMode,
            onOpenDetail = { onOpenDetail(it.id, it.occurrenceDate) },
            onCreate = { onOpenEdit(null, navigationDate) },
        )
    }
    if (showJumpMonthSheet) {
        ModalBottomSheet(onDismissRequest = { showJumpMonthSheet = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (showYearPicker) {
                    Text("选择年份", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("可滚动选择 1–9999 年", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val yearRows = 2_500
                    val yearListState = rememberLazyListState(
                        initialFirstVisibleItemIndex = ((pickerYear - 1) / 4).coerceIn(0, yearRows - 1),
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(420.dp),
                        state = yearListState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(yearRows) { rowIndex ->
                            val firstYear = rowIndex * 4 + 1
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                (firstYear..minOf(firstYear + 3, 9_999)).forEach { year ->
                                    OutlinedButton(
                                        onClick = { pickerYear = year; showYearPicker = false },
                                        modifier = Modifier.weight(1f),
                                    ) { Text(year.toString()) }
                                }
                            }
                        }
                    }
                } else {
                    Text("选择月份", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { showYearPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("$pickerYear 年 ▾", style = MaterialTheme.typography.titleMedium)
                    }
                    (1..12).toList().chunked(4).forEach { months ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            months.forEach { month ->
                                OutlinedButton(
                                    onClick = {
                                        viewModel.jumpToMonth(YearMonth.of(pickerYear, month))
                                        showJumpMonthSheet = false
                                    },
                                    modifier = Modifier.weight(1f),
                                ) { Text("${month}月") }
                            }
                        }
                    }
                }
                OutlinedButton(onClick = { showJumpMonthSheet = false }, modifier = Modifier.fillMaxWidth()) { Text("取消") }
            }
        }
    }
}

@Composable
internal fun ModeSelector(current: HomeViewMode, onChange: (HomeViewMode) -> Unit) {
    val items = listOf(HomeViewMode.MONTH to "月", HomeViewMode.WEEK to "周", HomeViewMode.DAY to "日")
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        items.forEachIndexed { index, (mode, label) ->
            SegmentedButton(
                selected = current == mode,
                onClick = { onChange(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, items.size),
            ) { Text(label) }
        }
    }
}


