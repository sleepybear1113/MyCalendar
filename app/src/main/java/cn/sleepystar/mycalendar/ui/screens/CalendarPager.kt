package cn.sleepystar.mycalendar.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import cn.sleepystar.mycalendar.data.model.HomeViewMode
import cn.sleepystar.mycalendar.data.model.WeekStartDay
import cn.sleepystar.mycalendar.util.CalendarPageAxis
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalDate

@Composable
internal fun CalendarPager(
    selectedDate: LocalDate,
    mode: HomeViewMode,
    weekStart: WeekStartDay,
    onDateChange: (LocalDate) -> Unit,
    content: @Composable (LocalDate) -> Unit,
) = key(mode, weekStart) {
    val axis = remember { CalendarPageAxis(mode, weekStart) }
    val pager = rememberPagerState(initialPage = axis.index(selectedDate), pageCount = { axis.pageCount })
    val selection by rememberUpdatedState(selectedDate)
    val onSelected by rememberUpdatedState(onDateChange)
    val selectedPage = axis.index(selectedDate)

    // Date picker, Today and widget deep links can reposition the pager independently of gestures.
    LaunchedEffect(selectedPage) {
        if (pager.settledPage != selectedPage) pager.scrollToPage(selectedPage)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { page ->
            if (page != axis.index(selection)) onSelected(axis.date(page, selection))
        }
    }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxWidth().testTag("calendar-pager"),
        key = { it },
        beyondViewportPageCount = 1,
        verticalAlignment = Alignment.Top,
    ) { page -> content(axis.date(page, selectedDate)) }
}
