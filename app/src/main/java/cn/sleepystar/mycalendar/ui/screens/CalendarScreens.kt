package cn.sleepystar.mycalendar.ui.screens

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Build
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.data.model.AppSettings
import cn.sleepystar.mycalendar.data.model.AppFontStyle
import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.data.model.PermissionState
import cn.sleepystar.mycalendar.data.model.ThemeMode
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.data.model.WidgetClickBehavior
import cn.sleepystar.mycalendar.data.model.WidgetInstanceConfig
import cn.sleepystar.mycalendar.data.model.WidgetViewMode
import cn.sleepystar.mycalendar.reminder.defaultReminderSlots
import cn.sleepystar.mycalendar.ui.components.DayTimeline
import cn.sleepystar.mycalendar.ui.components.MonthGrid
import cn.sleepystar.mycalendar.ui.components.PermissionRationaleSheet
import cn.sleepystar.mycalendar.ui.components.WeekStrip
import cn.sleepystar.mycalendar.ui.viewmodel.AgendaGroupUi
import cn.sleepystar.mycalendar.ui.viewmodel.AgendaViewModel
import cn.sleepystar.mycalendar.ui.viewmodel.HomeUiState
import cn.sleepystar.mycalendar.ui.viewmodel.HomeViewModel
import cn.sleepystar.mycalendar.ui.viewmodel.SettingsViewModel
import cn.sleepystar.mycalendar.ui.viewmodel.simpleViewModelFactory
import cn.sleepystar.mycalendar.util.buildMonthGrid
import cn.sleepystar.mycalendar.util.defaultReminderMinute
import cn.sleepystar.mycalendar.util.expandEventsForRange
import cn.sleepystar.mycalendar.util.formatDateForUi
import cn.sleepystar.mycalendar.util.formatDateTimeForUi
import cn.sleepystar.mycalendar.util.monthLabel
import cn.sleepystar.mycalendar.util.placeOverlappingEvents
import cn.sleepystar.mycalendar.util.weekDays
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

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
                        text = monthLabel(state.currentMonth),
                        modifier = Modifier.clickable {
                            pickerYear = state.currentMonth.year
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
                    TextButton(onClick = { onOpenEdit(null, state.selectedDate) }) { Text("新增") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (state.showSystemBanner) {
                InfoBanner(
                    title = "系统日历未开启",
                    message = "到设置页开启读取系统日历后，这里会合并展示系统事件。",
                )
            }
            ModeSelector(
                current = state.currentViewMode,
                onChange = viewModel::setViewMode,
            )
            val contentKey = when (state.currentViewMode) {
                HomeViewMode.MONTH -> "month-${state.currentMonth}"
                HomeViewMode.WEEK -> "week-${state.weekDates.firstOrNull() ?: state.selectedDate}"
                HomeViewMode.DAY -> "day-${state.selectedDate}"
            }
            SwipeNavigationContainer(
                contentKey = contentKey,
                onSwipePrevious = {
                    viewModel.goToPreviousPeriod()
                },
                onSwipeNext = {
                    viewModel.goToNextPeriod()
                },
            ) { adjacent ->
                val pageDate = when (adjacent) {
                    SwipeAdjacent.PREVIOUS -> state.selectedDate.moveForView(state.currentViewMode, -1)
                    SwipeAdjacent.NEXT -> state.selectedDate.moveForView(state.currentViewMode, 1)
                    null -> state.selectedDate
                }
                CalendarPeriodContent(
                    state = state,
                    pageDate = pageDate,
                    onDateClick = viewModel::setSelectedDate,
                    onEventClick = { onOpenDetail(it.id, it.occurrenceDate) },
                )
            }

            SelectedDaySection(
                selectedDate = state.selectedDate,
                instances = state.selectedDateInstances,
                onOpenDetail = { onOpenDetail(it.id, it.occurrenceDate) },
                onOpenEdit = { onOpenEdit(null, state.selectedDate) },
            )
        }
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
private fun CalendarPeriodContent(
    state: HomeUiState,
    pageDate: LocalDate,
    onDateClick: (LocalDate) -> Unit,
    onEventClick: (CalendarEventInstance) -> Unit,
) {
    val isCurrentPage = pageDate == state.selectedDate
    val holidayMap = if (isCurrentPage) state.holidayMap else emptyMap()
    when (state.currentViewMode) {
        HomeViewMode.MONTH -> {
            val displayedMonth = pageDate.withDayOfMonth(1)
            val grid = buildMonthGrid(displayedMonth, state.settings.weekStartDay)
            val instances = expandEventsForRange(state.visibleEvents, grid.first().first(), grid.last().last())
            MonthGrid(
                grid = grid,
                displayedMonth = displayedMonth,
                selectedDate = pageDate,
                monthInstances = instances,
                holidayMap = holidayMap,
                showWeekNumber = state.settings.showWeekNumber,
                showWeekNumberPrefix = state.settings.showWeekNumberPrefix,
                weekStartDay = state.settings.weekStartDay,
                showLunar = state.settings.showLunar,
                showHoliday = state.settings.showHoliday,
                showWorkday = state.settings.showWorkday,
                dateFontScale = state.settings.dateFontScale,
                onDateClick = onDateClick,
            )
        }
        HomeViewMode.WEEK -> {
            val week = weekDays(pageDate, state.settings.weekStartDay)
            WeekStrip(
                weekDates = week,
                instances = expandEventsForRange(state.visibleEvents, week.first(), week.last()),
                holidayMap = holidayMap,
                showWeekNumber = state.settings.showWeekNumber,
                showWeekNumberPrefix = state.settings.showWeekNumberPrefix,
                weekStartDay = state.settings.weekStartDay,
                showLunar = state.settings.showLunar,
                showHoliday = state.settings.showHoliday,
                showWorkday = state.settings.showWorkday,
                dateFontScale = state.settings.dateFontScale,
                onDateClick = onDateClick,
                onEventClick = onEventClick,
            )
        }
        HomeViewMode.DAY -> {
            val instances = expandEventsForRange(state.visibleEvents, pageDate, pageDate)
            DayTimeline(
                selectedDate = pageDate,
                instances = instances,
                placements = placeOverlappingEvents(instances.filter { !it.allDay }),
                holidayMap = holidayMap,
                showLunar = state.settings.showLunar,
                showHoliday = state.settings.showHoliday,
                onEventClick = onEventClick,
            )
        }
    }
}

private fun LocalDate.moveForView(mode: HomeViewMode, offset: Long): LocalDate = when (mode) {
    HomeViewMode.MONTH -> {
        val target = YearMonth.from(this).plusMonths(offset)
        target.atDay(dayOfMonth.coerceAtMost(target.lengthOfMonth()))
    }
    HomeViewMode.WEEK -> plusWeeks(offset)
    HomeViewMode.DAY -> plusDays(offset)
}

private enum class SwipeAdjacent { PREVIOUS, NEXT }

@Composable
private fun SwipeNavigationContainer(
    contentKey: Any,
    onSwipePrevious: () -> Unit,
    onSwipeNext: () -> Unit,
    content: @Composable (SwipeAdjacent?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var totalDrag by remember { mutableStateOf(0f) }
    var containerWidthPx by remember { mutableStateOf(1) }
    var dragOffsetPx by remember { mutableStateOf(0f) }
    var isAnimating by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
            .onSizeChanged { containerWidthPx = it.width.coerceAtLeast(1) }
            .pointerInput(contentKey, onSwipePrevious, onSwipeNext, containerWidthPx) {
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, dragAmount ->
                    if (isAnimating) return@detectHorizontalDragGestures
                    change.consume()
                    totalDrag += dragAmount
                    dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(-containerWidthPx.toFloat(), containerWidthPx.toFloat())
                },
                onDragEnd = {
                    if (isAnimating) return@detectHorizontalDragGestures
                    val threshold = containerWidthPx * 0.05f
                    scope.launch {
                        isAnimating = true
                        when {
                            totalDrag > threshold -> {
                                animateFloat(
                                    from = dragOffsetPx,
                                    to = containerWidthPx.toFloat(),
                                    durationMillis = 320,
                                    easing = LinearOutSlowInEasing,
                                ) { value -> dragOffsetPx = value }
                                onSwipePrevious()
                                dragOffsetPx = 0f
                            }
                            totalDrag < -threshold -> {
                                animateFloat(
                                    from = dragOffsetPx,
                                    to = -containerWidthPx.toFloat(),
                                    durationMillis = 320,
                                    easing = LinearOutSlowInEasing,
                                ) { value -> dragOffsetPx = value }
                                onSwipeNext()
                                dragOffsetPx = 0f
                            }
                            else -> {
                                animateFloat(
                                    from = dragOffsetPx,
                                    to = 0f,
                                    durationMillis = 260,
                                ) { value -> dragOffsetPx = value }
                            }
                        }
                        totalDrag = 0f
                        isAnimating = false
                    }
                },
                onDragCancel = {
                    totalDrag = 0f
                    scope.launch {
                        animateFloat(from = dragOffsetPx, to = 0f, durationMillis = 260) { value -> dragOffsetPx = value }
                    }
                },
            )
        }
    ) {
        val adjacent = when {
            dragOffsetPx > 0f -> SwipeAdjacent.PREVIOUS
            dragOffsetPx < 0f -> SwipeAdjacent.NEXT
            else -> null
        }
        if (adjacent != null) {
            Box(
                modifier = Modifier.offset {
                    IntOffset(
                        if (adjacent == SwipeAdjacent.PREVIOUS) dragOffsetPx.toInt() - containerWidthPx else dragOffsetPx.toInt() + containerWidthPx,
                        0,
                    )
                }
            ) {
                content(adjacent)
            }
        }
        Box(
            modifier = Modifier.offset {
                IntOffset(dragOffsetPx.toInt(), 0)
            }
        ) {
            content(null)
        }
    }
}

private suspend fun animateFloat(
    from: Float,
    to: Float,
    durationMillis: Int,
    easing: Easing = FastOutSlowInEasing,
    onFrame: (Float) -> Unit,
) {
    androidx.compose.animation.core.animate(
        initialValue = from,
        targetValue = to,
        animationSpec = tween(durationMillis = durationMillis, easing = easing),
    ) { value, _ ->
        onFrame(value)
    }
}

@Composable
private fun ModeSelector(current: HomeViewMode, onChange: (HomeViewMode) -> Unit) {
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

@Composable
private fun SelectedDaySection(
    selectedDate: LocalDate,
    instances: List<CalendarEventInstance>,
    onOpenDetail: (CalendarEventInstance) -> Unit,
    onOpenEdit: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = formatDateForUi(selectedDate), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(text = "${instances.size} 条日程", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onOpenEdit) { Text("快速新建") }
        }
        if (instances.isEmpty()) {
            InfoBanner(title = "当天暂无日程", message = "点击快速新建可直接带入当前选中日期。")
        } else {
            instances.sortedWith(compareBy<CalendarEventInstance> { it.start }.thenBy { it.end }).forEach { instance ->
                EventCard(instance = instance, onClick = { onOpenDetail(instance) })
            }
        }
    }
}

@Composable
private fun EventCard(instance: CalendarEventInstance, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color(instance.colorArgb).copy(alpha = 0.12f)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = instance.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (instance.allDay) AssistChip(onClick = {}, label = { Text("全天") })
                AssistChip(onClick = {}, label = { Text(instance.event.kind.toDisplayText()) })
                AssistChip(onClick = {}, label = { Text(instance.event.sourceLabel) })
            }
            Text(text = if (instance.allDay) "全天事件" else "${instance.start.toLocalTime()} - ${instance.end.toLocalTime()}", style = MaterialTheme.typography.bodySmall)
            val summary = listOfNotNull(
                instance.event.location?.takeIf { it.isNotBlank() },
                instance.event.reminderMinute?.let { if (it == 0) "到点提醒" else "提前 $it 分钟" },
                instance.event.repeatRule.takeIf { it != EventRepeatRule.NONE }?.toDisplayText(),
            )
            if (summary.isNotEmpty()) {
                Text(text = summary.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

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

    LaunchedEffect(query) { viewModel.updateQuery(query) }
    LaunchedEffect(startDateText, endDateText) {
        viewModel.updateDateRange(startDateText.toLocalDateOrNull(), endDateText.toLocalDateOrNull())
    }
    LaunchedEffect(sourceFilter) { viewModel.updateSourceFilter(sourceFilter) }
    LaunchedEffect(kindFilter) { viewModel.updateKindFilter(kindFilter) }
    LaunchedEffect(colorFilter) { viewModel.updateColorFilter(colorFilter.toColorIntOrNull()) }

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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SimpleDropdown(label = "来源", value = sourceFilter, options = listOf("ALL" to "全部", "LOCAL" to "本地", "SYSTEM" to "系统"), modifier = Modifier.weight(1f)) { sourceFilter = it }
                        SimpleDropdown(label = "类型", value = kindFilter, options = listOf("ALL" to "全部", "ALL_DAY" to "全天", "NORMAL" to "普通", "BIRTHDAY" to "生日", "ANNIVERSARY" to "纪念日", "HOLIDAY" to "节日"), modifier = Modifier.weight(1f)) { kindFilter = it }
                    }
                    ColorPalettePicker(
                        label = "颜色筛选",
                        selectedColor = colorFilter.toColorIntOrNull() ?: 0,
                        onSelected = { colorFilter = it.toHex() },
                    )
                    OutlinedTextField(value = colorFilter, onValueChange = { colorFilter = it }, modifier = Modifier.fillMaxWidth(), label = { Text("颜色筛选（#AARRGGBB，留空表示全部）") })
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
            if (state.groups.isEmpty()) {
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
private fun AgendaGroupCard(group: AgendaGroupUi, onOpenDetail: (Long, LocalDate?) -> Unit, onOpenEdit: (Long?, LocalDate?) -> Unit) {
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
                                0 -> onOpenWidgetConfig(0)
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
            val permission = Manifest.permission.READ_CALENDAR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                calendarPermissionLauncher.launch(permission)
            } else {
                viewModel.setSystemCalendarPermission(PermissionState.GRANTED)
                viewModel.setReadSystemCalendarEnabled(true)
                showCalendarPermissionSheet.value = false
            }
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                calendarWritePermissionLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
            } else {
                viewModel.setSystemCalendarPermission(PermissionState.GRANTED)
                viewModel.setReadSystemCalendarEnabled(true)
                viewModel.setWriteSystemCalendarEnabled(true)
                showWriteCalendarPermissionSheet.value = false
            }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailScreen(
    app: CalendarAppContainer,
    eventId: Long,
    occurrenceDate: LocalDate?,
    onBack: () -> Unit,
    onEdit: (Long, LocalDate?) -> Unit,
) {
    var event by remember(eventId) { mutableStateOf<CalendarEvent?>(null) }
    var isLoading by remember(eventId) { mutableStateOf(true) }
    var showDeleteSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(eventId) {
        isLoading = true
        event = app.calendarRepository.getEvent(eventId)
        isLoading = false
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("事件详情") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                actions = { if (event?.canEdit == true) TextButton(onClick = { onEdit(eventId, occurrenceDate) }) { Text("编辑") } },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val current = event
            if (current == null) {
                if (isLoading) {
                    InfoBanner(title = "正在加载事件", message = "请稍候…")
                } else {
                    InfoBanner(title = "没有找到对应事件", message = "该事件可能已被删除或系统日历缓存尚未同步。")
                }
                return@Column
            }
            val occurrenceInstance = remember(current, occurrenceDate) {
                occurrenceDate?.let { targetDate ->
                    expandEventsForRange(listOf(current), targetDate, targetDate).firstOrNull { it.occurrenceDate == targetDate }
                }
            }
            val displayStart = occurrenceInstance?.start ?: current.start
            val displayEnd = occurrenceInstance?.end ?: current.end
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(current.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(current.sourceLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (current.readOnly) InfoBanner(title = "系统事件只读", message = "请在设置中开启“写入系统日历”并授予读写权限后，再编辑或删除该事件。")
                }
            }
            SettingsCard(title = "时间与提醒") {
                DetailRow("时间", if (current.allDay) "全天：${formatDateForUi(displayStart.toLocalDate())}" else "${formatDateTimeForUi(displayStart, false)} - ${formatDateTimeForUi(displayEnd, false)}")
                DetailRow("时长", formatDurationForUi(displayStart, displayEnd, current.allDay))
                DetailRow("提醒", reminderText(current.reminderMinute))
                DetailRow("提醒方式", buildList {
                    if (current.remindSystemCalendar) add("系统级提醒")
                    if (current.remindInApp) add("APP提醒")
                    if (current.remindSystemClock) add("系统闹钟")
                }.takeIf { it.isNotEmpty() }?.joinToString("、") ?: "不提醒")
            }
            SettingsCard(title = "详细信息") {
                DetailRow("标签", current.kind.toDisplayText())
                DetailRow(
                    "来源",
                    when {
                        current.sourceType == EventSourceType.LOCAL && current.systemEventId != null -> "本地事件，已同步至系统日历"
                        current.sourceType == EventSourceType.LOCAL -> "本地事件，可编辑"
                        current.readOnly -> "系统事件，只读"
                        else -> "系统事件，可编辑"
                    },
                )
                DetailRow("地点", current.location ?: "未填写")
                DetailRow("重复", current.repeatRule.toDisplayText())
                DetailRow("同步状态", current.toSyncStatusText())
                DetailRow("颜色", current.colorArgb.toHex())
                Text("备注", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(current.description.ifBlank { "暂无备注" }, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(modifier = Modifier.weight(1f))
            if (current.canDelete) {
                Button(onClick = { showDeleteSheet = true }, modifier = Modifier.fillMaxWidth()) { Text("删除事件") }
            }
        }
    }
    if (showDeleteSheet && event != null) {
        PermissionRationaleSheet(
            visible = true,
            title = "删除事件",
            reason = if (event!!.repeatRule == EventRepeatRule.NONE) "确认后会删除当前事件。" else "当前策略只删除当前实例，不影响其他重复实例。",
            impact = "删除成功后可以在列表中重新创建。",
            confirmText = if (event!!.repeatRule == EventRepeatRule.NONE) "删除" else "仅删除当前实例",
            cancelText = "取消",
            onConfirm = {
                scope.launch {
                    val current = event ?: return@launch
                    val deletedCurrentOccurrence = current.repeatRule != EventRepeatRule.NONE && occurrenceDate != null
                    val deleted = if (deletedCurrentOccurrence) {
                        app.calendarRepository.deleteOccurrence(current.id, occurrenceDate)
                    } else {
                        app.calendarRepository.deleteEvent(current.id)
                    }
                    showDeleteSheet = false
                    if (deleted == null) {
                        snackbarHostState.showSnackbar("无法删除该事件：系统日历事件需要先开启“写入系统日历”并授权，或事件已不存在。")
                        return@launch
                    }
                    val result = snackbarHostState.showSnackbar(
                        message = if (deletedCurrentOccurrence) "已仅删除当前这一次，未来重复实例保留" else "事件已删除",
                        actionLabel = "撤销",
                        withDismissAction = true,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        app.calendarRepository.restoreEvent(current)
                        event = app.calendarRepository.getEvent(current.id)
                    } else {
                        onBack()
                    }
                }
            },
            onCancel = { showDeleteSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditEventScreen(
    app: CalendarAppContainer,
    eventId: Long?,
    selectedDate: LocalDate?,
    onBack: () -> Unit,
    onDone: (Long) -> Unit,
) {
    var initialEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    var historyEvents by remember { mutableStateOf<List<CalendarEvent>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(eventId) {
        initialEvent = eventId?.let { app.calendarRepository.getEvent(it) }
        historyEvents = app.calendarRepository.getAllEvents().filter { it.id != eventId }
        loaded = true
    }
    val baseDate = selectedDate ?: initialEvent?.start?.toLocalDate() ?: LocalDate.now()
    val draft = remember(initialEvent, baseDate) {
        val roundedNow = roundUpToNextHalfHour(LocalDateTime.now())
        val event = initialEvent ?: CalendarEvent(
            id = 0,
            title = "",
            description = "",
            location = "",
            start = if (baseDate == LocalDate.now()) roundedNow else baseDate.atTime(9, 0),
            end = if (baseDate == LocalDate.now()) roundedNow.plusHours(1) else baseDate.atTime(10, 0),
            allDay = false,
            colorArgb = 0xFF6750A4.toInt(),
            kind = EventKind.NORMAL,
            repeatRule = EventRepeatRule.NONE,
            sourceType = EventSourceType.LOCAL,
            readOnly = false,
            systemEventId = null,
            reminderMinute = defaultReminderMinute(EventKind.NORMAL),
            excludedDates = emptySet(),
            createdAtEpochMillis = System.currentTimeMillis(),
            updatedAtEpochMillis = System.currentTimeMillis(),
        )
        event
    }
    var title by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.title) }
    var description by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.description) }
    var location by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.location.orEmpty()) }
    var startDateText by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.start.toLocalDate().toString()) }
    var startTimeText by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.start.toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString()) }
    var endDateText by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.end.toLocalDate().toString()) }
    var endTimeText by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.end.toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString()) }
    var allDay by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.allDay) }
    var kind by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.kind) }
    var repeatRule by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.repeatRule) }
    var reminderMinutes by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.reminderMinute?.toString().orEmpty()) }
    var remindSystemCalendar by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.remindSystemCalendar) }
    var remindInApp by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.remindInApp) }
    var remindSystemClock by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.remindSystemClock) }
    var colorText by rememberSaveable(initialEvent?.id) { mutableStateOf(draft.colorArgb.toHex()) }
    var warning by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var autoAdjustedAllDay by rememberSaveable(initialEvent?.id) { mutableStateOf(false) }
    var showDiscardSheet by remember { mutableStateOf(false) }
    val isReadOnly = initialEvent?.readOnly == true
    val dirtySnapshot = remember(title, description, location, startDateText, startTimeText, endDateText, endTimeText, allDay, kind, repeatRule, reminderMinutes, remindSystemCalendar, remindInApp, remindSystemClock, colorText) {
        listOf(title, description, location, startDateText, startTimeText, endDateText, endTimeText, allDay.toString(), kind.name, repeatRule.name, reminderMinutes, remindSystemCalendar.toString(), remindInApp.toString(), remindSystemClock.toString(), colorText).joinToString("|")
    }
    val initialSnapshot = remember(initialEvent) {
        listOf(
            draft.title,
            draft.description,
            draft.location.orEmpty(),
            draft.start.toLocalDate().toString(),
            draft.start.toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString(),
            draft.end.toLocalDate().toString(),
            draft.end.toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString(),
            draft.allDay.toString(),
            draft.kind.name,
            draft.repeatRule.name,
            draft.reminderMinute?.toString().orEmpty(),
            draft.remindSystemCalendar.toString(),
            draft.remindInApp.toString(),
            draft.remindSystemClock.toString(),
            draft.colorArgb.toHex(),
        ).joinToString("|")
    }
    val isDirty = dirtySnapshot != initialSnapshot
    val scope = rememberCoroutineScope()
    val titleSuggestions = remember(title, historyEvents) {
        val query = title.trim()
        if (query.isBlank()) emptyList()
        else historyEvents
            .filter { it.title.contains(query, ignoreCase = true) }
            .filter { !it.start.isAfter(LocalDateTime.now()) }
            .sortedByDescending { it.start }
            .distinctBy { it.title }
    }

    LaunchedEffect(startDateText, endDateText, allDay) {
        val startDate = startDateText.toLocalDateOrNull()
        val endDate = endDateText.toLocalDateOrNull()
        if (allDay && startDate != null && endDate != null && startDate != endDate) {
            allDay = false
            autoAdjustedAllDay = true
        } else if (startDate != null && endDate != null && startDate == endDate) {
            autoAdjustedAllDay = false
        }
    }

    // 顶栏与底部两个保存入口共用同一套校验/构建/保存逻辑，避免重复实现导致两处行为漂移。
    val onSave: () -> Unit = {
        scope.launch {
            val parsedStart = parseDateTime(startDateText, startTimeText) ?: run {
                error = "请输入合法的开始时间"
                return@launch
            }
            val parsedEnd = parseDateTime(endDateText, endTimeText) ?: run {
                error = "请输入合法的结束时间"
                return@launch
            }
            if (title.isBlank()) {
                error = "标题必填"
                return@launch
            }
            if (!parsedEnd.isAfter(parsedStart)) {
                error = "结束时间必须晚于开始时间"
                return@launch
            }
            val reminder = reminderMinutes.toIntOrNull()?.takeIf { it >= 0 }
            warning = reminder?.let { parsedStart.minusMinutes(it.toLong()) }
                ?.let { if (it.isBefore(LocalDateTime.now())) "提醒时间已过，保存后不会触发本次提醒。" else null }
            val effectiveAllDay = allDay && parsedStart.toLocalDate() == parsedEnd.toLocalDate()
            val event = (initialEvent ?: draft).copy(
                id = initialEvent?.id ?: 0,
                title = title.trim(),
                description = description.trim(),
                location = location.trim().ifBlank { null },
                start = parsedStart,
                end = parsedEnd,
                allDay = effectiveAllDay,
                colorArgb = colorText.toColorIntOrNull() ?: draft.colorArgb,
                kind = kind,
                repeatRule = repeatRule,
                sourceType = (initialEvent ?: draft).sourceType,
                readOnly = false,
                reminderMinute = reminder,
                remindSystemCalendar = remindSystemCalendar,
                remindInApp = remindInApp,
                remindSystemClock = remindSystemClock,
                updatedAtEpochMillis = System.currentTimeMillis(),
            )
            val id = app.calendarRepository.saveEvent(event)
            onDone(id)
        }
    }

    Scaffold(topBar = {
        CenterAlignedTopAppBar(
            title = { Text(if (initialEvent == null) "新建事件" else "编辑事件") },
            navigationIcon = { TextButton(onClick = if (isDirty) ({ showDiscardSheet = true }) else onBack) { Text("返回") } },
            actions = { if (!isReadOnly) TextButton(onClick = onSave) { Text("保存") } }
        )
    }) { padding ->
        val contentModifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
        if (loaded && isReadOnly) {
            Column(modifier = contentModifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                InfoBanner(title = "系统事件只读", message = "当前事件来自系统日历，首版不允许在编辑页修改或写入系统日历。")
                Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回详情") }
            }
        } else {
            Column(modifier = contentModifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TemplateRow(current = kind, allDay = allDay, onSelect = { template ->
                    when (template) {
                        EventKind.BIRTHDAY -> {
                            kind = template
                            repeatRule = EventRepeatRule.YEARLY
                            allDay = true
                        }
                        EventKind.ANNIVERSARY -> {
                            kind = template
                            repeatRule = EventRepeatRule.YEARLY
                        }
                        else -> {
                            kind = template
                        }
                    }
                }, onAllDay = { allDay = it })
                if (error != null) InfoBanner(title = "校验失败", message = error!!)
                if (autoAdjustedAllDay) InfoBanner(title = "全天已自动取消", message = "全天事件被修改为跨天后，已自动取消全天标记。")
                if (warning != null) InfoBanner(title = "提醒提示", message = warning!!)
                OutlinedTextField(value = title, onValueChange = { title = it }, modifier = Modifier.fillMaxWidth(), label = { Text("标题") })
                if (titleSuggestions.isNotEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("历史事件联想", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LazyColumn(modifier = Modifier.height(180.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(titleSuggestions, key = { it.id }) { suggestion ->
                                OutlinedButton(
                                    onClick = {
                                        val targetDate = startDateText.toLocalDateOrNull() ?: baseDate
                                        val suggestionDuration = Duration.between(suggestion.start, suggestion.end)
                                        val nextStart = targetDate.atTime(suggestion.start.toLocalTime())
                                        val nextEnd = nextStart.plus(suggestionDuration)
                                        title = suggestion.title
                                        description = suggestion.description
                                        location = suggestion.location.orEmpty()
                                        startDateText = nextStart.toLocalDate().toString()
                                        startTimeText = nextStart.toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString()
                                        endDateText = nextEnd.toLocalDate().toString()
                                        endTimeText = nextEnd.toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString()
                                        allDay = suggestion.allDay && nextStart.toLocalDate() == nextEnd.toLocalDate()
                                        kind = suggestion.kind
                                        repeatRule = suggestion.repeatRule
                                        reminderMinutes = suggestion.reminderMinute?.toString().orEmpty()
                                        colorText = suggestion.colorArgb.toHex()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(suggestion.title, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${suggestion.start.toLocalTime()} - ${suggestion.end.toLocalTime()} · ${suggestion.location ?: "未填写地点"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            }
                        }
                    }
                }
                DatePickerField(label = "开始日期", value = startDateText) { startDateText = it }
                TimePickerField(label = "开始时间", value = startTimeText) { startTimeText = it }
                DatePickerField(label = "结束日期", value = endDateText) { endDateText = it }
                TimePickerField(label = "结束时间", value = endTimeText) { endTimeText = it }
                ToggleRow(label = "全天事件", checked = allDay) { allDay = it }
                SimpleDropdown(label = "类型", value = kind.name, options = listOf("NORMAL" to "普通", "BIRTHDAY" to "生日", "ANNIVERSARY" to "纪念日", "HOLIDAY" to "节日"), onSelected = { kind = EventKind.valueOf(it) })
                SimpleDropdown(label = "重复", value = repeatRule.name, options = listOf("NONE" to "不重复", "DAILY" to "每天", "WEEKLY" to "每周", "MONTHLY" to "每月", "YEARLY" to "每年"), onSelected = { repeatRule = EventRepeatRule.valueOf(it) })
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = "提醒", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReminderChip(label = "无", value = "", current = reminderMinutes) { reminderMinutes = it }
                        listOf(0, 5, 10, 15, 30, 60).forEach { minutes ->
                            ReminderChip(
                                label = if (minutes == 0) "0（到点）" else "$minutes 分",
                                value = minutes.toString(),
                                current = reminderMinutes,
                            ) { reminderMinutes = it }
                        }
                    }
                    OutlinedTextField(value = reminderMinutes, onValueChange = { reminderMinutes = it }, modifier = Modifier.fillMaxWidth(), label = { Text("提醒分钟数（留空=不提醒，0=到点提醒）") })
                }
                ToggleRow(label = "系统级提醒", checked = remindSystemCalendar) { remindSystemCalendar = it }
                ToggleRow(label = "APP提醒", checked = remindInApp) { remindInApp = it }
                ToggleRow(label = "系统闹钟", checked = remindSystemClock) { remindSystemClock = it }
                Text(
                    text = "系统闹钟：仅在提醒时间落在未来 24 小时内时写入系统时钟，且创建后无法随日程修改自动取消。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ColorPalettePicker(
                    label = "事件颜色",
                    selectedColor = colorText.toColorIntOrNull() ?: draft.colorArgb,
                    onSelected = { colorText = it.toHex() },
                )
                HexColorField(label = "事件颜色", value = colorText, onChanged = { colorText = it })
                OutlinedTextField(value = location, onValueChange = { location = it }, modifier = Modifier.fillMaxWidth(), label = { Text("地点") })
                OutlinedTextField(value = description, onValueChange = { description = it }, modifier = Modifier.fillMaxWidth(), label = { Text("备注") }, minLines = 3)
                Button(onClick = onSave, modifier = Modifier.fillMaxWidth(), enabled = !isReadOnly) { Text("保存") }
            }
        }
    }

    if (showDiscardSheet) {
        PermissionRationaleSheet(
            visible = true,
            title = "放弃本次编辑？",
            reason = "你有尚未保存的修改，离开后将不会保留。",
            impact = "返回后可以重新进入编辑页继续修改。",
            confirmText = "放弃更改",
            cancelText = "继续编辑",
            onConfirm = onBack,
            onCancel = { showDiscardSheet = false },
        )
    }
}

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
            targetDate = LocalDate.now(),
            accentColorArgb = 0xFF6750A4.toInt(),
            updatedAtEpochMillis = System.currentTimeMillis(),
        )
    }
    val current = config ?: return
    var viewMode by rememberSaveable(widgetId) { mutableStateOf(current.viewMode) }
    var sizePreset by rememberSaveable(widgetId) { mutableStateOf(current.sizePreset) }
    var transparency by rememberSaveable(widgetId) { mutableStateOf(current.transparency.toFloat()) }
    var showLunar by rememberSaveable(widgetId) { mutableStateOf(current.showLunar) }
    var showHoliday by rememberSaveable(widgetId) { mutableStateOf(current.showHoliday) }
    var showWeekNumber by rememberSaveable(widgetId) { mutableStateOf(current.showWeekNumber) }
    var clickBehavior by rememberSaveable(widgetId) {
        mutableStateOf(current.clickBehavior)
    }
    var targetDateText by rememberSaveable(widgetId) { mutableStateOf(current.targetDate?.toString().orEmpty()) }
    var accentColor by rememberSaveable(widgetId) { mutableStateOf(current.accentColorArgb.toHex()) }
    var widgetFontScale by rememberSaveable(widgetId) { mutableStateOf(current.fontScale) }
    var widgetDateFontScale by rememberSaveable(widgetId) { mutableStateOf(current.dateFontScale) }
    Scaffold(topBar = { CenterAlignedTopAppBar(title = { Text("Widget 配置") }, navigationIcon = { TextButton(onClick = onBack) { Text("返回") } }) }) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SimpleDropdown(label = "视图模式", value = viewMode.name, options = listOf("MONTH" to "月", "WEEK" to "周", "DAY" to "日"), onSelected = { viewMode = WidgetViewMode.valueOf(it) })
            SimpleDropdown(label = "尺寸预设", value = sizePreset, options = listOf("2x2" to "2x2", "4x2" to "4x2", "4x4" to "4x4", "5x4" to "5x4", "6x4" to "6x4"), onSelected = { sizePreset = it })
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("透明度：${transparency.toInt()}%", style = MaterialTheme.typography.bodyMedium)
                androidx.compose.material3.Slider(
                    value = transparency,
                    onValueChange = { transparency = it },
                    valueRange = 0f..100f,
                )
                Text(
                    text = "0% = 最不透明，100% = 完全透明。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ToggleRow(label = "显示农历", checked = showLunar) { showLunar = it }
            ToggleRow(label = "显示节假日", checked = showHoliday) { showHoliday = it }
            ToggleRow(label = "显示周号", checked = showWeekNumber) { showWeekNumber = it }
            Text("Widget 字号：${"%.2f".format(widgetFontScale)}x", style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Slider(value = widgetFontScale, onValueChange = { widgetFontScale = it }, valueRange = 0.8f..1.4f, steps = 59)
            Text("Widget 日期字号：${"%.2f".format(widgetDateFontScale)}x", style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Slider(value = widgetDateFontScale, onValueChange = { widgetDateFontScale = it }, valueRange = 0.8f..1.4f, steps = 59)
            SimpleDropdown(label = "点击行为", value = clickBehavior.name, options = listOf("HOME" to "打开首页", "SPECIFIC_DATE" to "打开指定日期", "TODAY" to "打开今天"), onSelected = { clickBehavior = WidgetClickBehavior.valueOf(it) })
            Text(
                text = if (viewMode == WidgetViewMode.MONTH) "点击月历空白区域将按此行为打开应用。" else "点击日程条目会始终进入对应事件详情；点击其他区域将按此行为打开应用。",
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
                scope.launch {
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
                            accentColorArgb = accentColor.toColorIntOrNull() ?: current.accentColorArgb,
                            fontScale = widgetFontScale.toHundredthScale(),
                            dateFontScale = widgetDateFontScale.toHundredthScale(),
                            updatedAtEpochMillis = System.currentTimeMillis(),
                        )
                    )
                    onDone()
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("保存配置") }
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回") }
        }
    }
}

@Composable
private fun DatePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    val context = LocalContext.current
    val initialDate = value.toLocalDateOrNull() ?: LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(
            onClick = {
                DatePickerDialog(
                    context,
                    { _, year, month, dayOfMonth ->
                        onValueChange(LocalDate.of(year, month + 1, dayOfMonth).toString())
                    },
                    initialDate.year,
                    initialDate.monthValue - 1,
                    initialDate.dayOfMonth,
                ).show()
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = value.ifBlank { "请选择日期" }, modifier = Modifier.weight(1f))
            Text("选择")
        }
    }
}

@Composable
private fun TimePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    val context = LocalContext.current
    val initialTime = runCatching {
        java.time.LocalTime.parse(if (value.length == 5) "${value}:00" else value)
    }.getOrElse { java.time.LocalTime.of(9, 0) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(
            onClick = {
                TimePickerDialog(
                    context,
                    { _, hourOfDay, minute ->
                        onValueChange(String.format("%02d:%02d", hourOfDay, minute))
                    },
                    initialTime.hour,
                    initialTime.minute,
                    true,
                ).show()
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = value.ifBlank { "请选择时间" }, modifier = Modifier.weight(1f))
            Text("选择")
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun InfoBanner(title: String, message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

// 提醒快捷选项：value 为空串代表「无」（不提醒），其余为分钟数字串；与可输入文本框共用 reminderMinutes 状态。
@Composable
private fun ReminderChip(label: String, value: String, current: String, onSelect: (String) -> Unit) {
    FilterChip(
        selected = current.trim() == value,
        onClick = { onSelect(value) },
        label = { Text(label) },
    )
}

// 详情页提醒文案：null = 不提醒，0 = 到点提醒，N = 提前 N 分钟。
private fun reminderText(minute: Int?): String = when {
    minute == null -> "不提醒"
    minute == 0 -> "到点提醒"
    else -> "提前 $minute 分钟"
}

@Composable
private fun SimpleDropdown(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    onSelected: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(modifier = Modifier.fillMaxWidth().wrapContentHeight()) {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = options.firstOrNull { it.first == value }?.second ?: value,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("▼", style = MaterialTheme.typography.labelSmall)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (raw, display) ->
                    DropdownMenuItem(text = { Text(display) }, onClick = {
                        expanded = false
                        onSelected(raw)
                    })
                }
            }
        }
    }
}

@Composable
private fun HexColorField(label: String, value: String, onChanged: (String) -> Unit) {
    var draft by remember(value) { mutableStateOf(value) }
    val isValid = draft.toColorIntOrNull() != null
    LaunchedEffect(value) {
        draft = value
    }
    OutlinedTextField(
        value = draft,
        onValueChange = { input ->
            draft = input
            if (input.toColorIntOrNull() != null) onChanged(input)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        isError = !isValid,
        supportingText = {
            if (!isValid) Text("请输入 #AARRGGBB 格式，例如 #FF6750A4")
        },
        singleLine = true,
    )
}

@Composable
private fun ColorPalettePicker(
    label: String,
    selectedColor: Int,
    onSelected: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var red by remember(selectedColor) { mutableStateOf(android.graphics.Color.red(selectedColor).toFloat()) }
    var green by remember(selectedColor) { mutableStateOf(android.graphics.Color.green(selectedColor).toFloat()) }
    var blue by remember(selectedColor) { mutableStateOf(android.graphics.Color.blue(selectedColor).toFloat()) }
    var opacity by remember(selectedColor) { mutableStateOf(android.graphics.Color.alpha(selectedColor) / 255f) }
    fun publish() = onSelected(android.graphics.Color.argb((opacity * 255).toInt(), red.toInt(), green.toInt(), blue.toInt()))
    val palette = listOf(
        0xFF6750A4.toInt(), 0xFF1D4ED8.toInt(), 0xFF0F766E.toInt(), 0xFFB45309.toInt(),
        0xFFBE123C.toInt(), 0xFF7C3AED.toInt(), 0xFFF2ECFB.toInt(), 0xFFE6F4EA.toInt(),
        0xFFE6DFFF.toInt(), 0xFFD7E3FF.toInt(),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(30.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(selectedColor))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
            )
            Text(text = label, modifier = Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起" else "颜色选择器") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            palette.take(5).forEach { colorInt ->
                ColorSwatch(colorInt = colorInt, selected = selectedColor == colorInt, onSelected = onSelected)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            palette.drop(5).forEach { colorInt ->
                ColorSwatch(colorInt = colorInt, selected = selectedColor == colorInt, onSelected = onSelected)
            }
        }
        if (expanded) {
            ColorChannelSlider(label = "红", value = red, onValueChange = { red = it; publish() })
            ColorChannelSlider(label = "绿", value = green, onValueChange = { green = it; publish() })
            ColorChannelSlider(label = "蓝", value = blue, onValueChange = { blue = it; publish() })
            Text("不透明度：${(opacity * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            androidx.compose.material3.Slider(value = opacity, onValueChange = { opacity = it; publish() }, valueRange = 0f..1f)
        }
    }
}

@Composable
private fun ColorChannelSlider(label: String, value: Float, onValueChange: (Float) -> Unit) {
    Text("$label：${value.toInt()}", style = MaterialTheme.typography.bodySmall)
    androidx.compose.material3.Slider(value = value, onValueChange = onValueChange, valueRange = 0f..255f)
}

@Composable
private fun ColorSwatch(
    colorInt: Int,
    selected: Boolean,
    onSelected: (Int) -> Unit,
) {
    Box(
        modifier = Modifier
            .width(28.dp)
            .height(28.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color(colorInt))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = androidx.compose.foundation.shape.CircleShape,
            )
            .clickable { onSelected(colorInt) }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, modifier = Modifier.widthIn(max = 240.dp), overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TemplateRow(current: EventKind, allDay: Boolean, onSelect: (EventKind) -> Unit, onAllDay: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AssistChip(onClick = { onSelect(EventKind.NORMAL) }, label = { Text("普通事件") })
            AssistChip(onClick = { onAllDay(true) }, label = { Text("全天事件") })
            AssistChip(onClick = { onSelect(EventKind.BIRTHDAY) }, label = { Text("生日") })
            AssistChip(onClick = { onSelect(EventKind.ANNIVERSARY) }, label = { Text("纪念日") })
        }
        ToggleRow(label = "全天事件", checked = allDay, onCheckedChange = onAllDay)
    }
}

private fun String.toLocalDateOrNull(): LocalDate? = runCatching { if (isBlank()) null else LocalDate.parse(this.trim()) }.getOrNull()
private fun String.toColorIntOrNull(): Int? = trim()
    .takeIf { it.matches(Regex("#[0-9a-fA-F]{8}")) }
    ?.substring(1)
    ?.toLongOrNull(16)
    ?.toInt()
private fun Int.toHex(): String = String.format("#%08X", this)
private fun Float.toHundredthScale(): Float = (kotlin.math.round(this * 100f) / 100f).coerceIn(0.8f, 1.4f)
private fun EventKind.toDisplayText(): String = when (this) {
    EventKind.NORMAL -> "普通事件"
    EventKind.BIRTHDAY -> "生日"
    EventKind.ANNIVERSARY -> "纪念日"
    EventKind.HOLIDAY -> "节日 / 假期"
}

private fun EventRepeatRule.toDisplayText(): String = when (this) {
    EventRepeatRule.NONE -> "不重复"
    EventRepeatRule.DAILY -> "每天"
    EventRepeatRule.WEEKLY -> "每周"
    EventRepeatRule.MONTHLY -> "每月"
    EventRepeatRule.YEARLY -> "每年"
}

private fun PermissionState.toPermissionStatusText(granted: String, denied: String): String = when (this) {
    PermissionState.GRANTED -> granted
    PermissionState.DENIED -> denied
    PermissionState.UNKNOWN -> "尚未确认，将在打开开关时展示说明"
}

private fun CalendarEvent.toSyncStatusText(): String = when (sourceType) {
    EventSourceType.LOCAL -> "仅保存在本地数据库，并会同步刷新首页、列表和小组件。"
    EventSourceType.SYSTEM_IMPORTED -> if (readOnly) "由系统日历读取后缓存展示；开启系统日历写入并授权后可编辑。" else "已获系统日历读写权限，可从应用内编辑或删除。"
    EventSourceType.THIRD_PARTY_IMPORTED -> if (readOnly) "由第三方日历账户读取后缓存展示；开启系统日历写入并授权后可编辑。" else "已获日历读写权限，可从应用内编辑或删除第三方日历事件。"
}

private fun formatDurationForUi(start: LocalDateTime, end: LocalDateTime, allDay: Boolean): String {
    if (allDay) {
        val days = java.time.temporal.ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate()).coerceAtLeast(0) + 1
        return "$days 天"
    }
    return "${Duration.between(start, end).toMinutes().coerceAtLeast(0)} 分钟"
}

private fun roundUpToNextHalfHour(dateTime: LocalDateTime): LocalDateTime {
    val normalized = dateTime.withSecond(0).withNano(0)
    val minute = normalized.minute
    val nextMinute = when {
        minute == 0 || minute == 30 -> minute
        minute < 30 -> 30
        else -> 0
    }
    val base = if (minute > 30) normalized.plusHours(1) else normalized
    return base.withMinute(nextMinute)
}

private fun parseDateTime(dateText: String, timeText: String): LocalDateTime? {
    val date = dateText.toLocalDateOrNull() ?: return null
    val time = runCatching { java.time.LocalTime.parse(if (timeText.length == 5) "${timeText}:00" else timeText) }.getOrNull() ?: return null
    return date.atTime(time)
}






