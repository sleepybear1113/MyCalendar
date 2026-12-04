package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import cn.sleepystar.mycalendar.data.model.CalendarEventInstance
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.ui.viewmodel.HomeUiState
import java.time.LocalDate

@Composable
internal fun HomeCalendarBody(
    state: HomeUiState, syncMessage: String?, modifier: Modifier = Modifier,
    onDateChange: (LocalDate) -> Unit, onModeChange: (HomeViewMode) -> Unit,
    onOpenDetail: (CalendarEventInstance) -> Unit, onCreate: () -> Unit,
    navigationDate: LocalDate = state.selectedDate,
) {
    LazyColumn(modifier.fillMaxSize().testTag("home-list"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        syncMessage?.let { item(key = "sync") { InfoBanner("系统日历同步", it) } }
        if (state.showSystemBanner) item(key = "system-banner") {
            InfoBanner("系统日历未开启", "到设置页开启读取系统日历后，这里会合并展示系统事件。")
        }
        item(key = "mode") { ModeSelector(state.currentViewMode, onModeChange) }
        item(key = "calendar") {
            CalendarPager(navigationDate, state.currentViewMode, state.settings.weekStartDay, onDateChange) { date ->
                CalendarPeriodContent(state, date, onDateChange, onOpenDetail)
            }
        }
        if (state.currentViewMode != HomeViewMode.DAY) {
            if (navigationDate == state.selectedDate) selectedDayItems(navigationDate,
                state.selectedDateInstances, onOpenDetail, onCreate)
            else item(key = "loading-day") { Text("正在加载日程…") }
        }
    }
}
