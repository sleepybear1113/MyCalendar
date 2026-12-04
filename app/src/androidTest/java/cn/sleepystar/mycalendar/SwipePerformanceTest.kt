package cn.sleepystar.mycalendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.ui.screens.CalendarPager
import cn.sleepystar.mycalendar.ui.screens.CalendarPeriodContent
import cn.sleepystar.mycalendar.ui.screens.HomeCalendarBody
import cn.sleepystar.mycalendar.ui.viewmodel.HomeUiState
import cn.sleepystar.mycalendar.util.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SwipePerformanceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun delayedCalendarDataDoesNotJumpBackAfterTwoSwipes() {
        var navigationDate by mutableStateOf(LocalDate.of(2026, 10, 28))
        var loadedDate by mutableStateOf(navigationDate)
        val requests = mutableListOf<LocalDate>()
        compose.setContent {
            MaterialTheme {
                HomeCalendarBody(HomeUiState(selectedDate = loadedDate), null, navigationDate = navigationDate,
                    onDateChange = { navigationDate = it; requests += it }, onModeChange = {}, onOpenDetail = {}, onCreate = {})
            }
        }
        val pager = compose.onNodeWithTag("calendar-pager")
        pager.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        pager.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(listOf(LocalDate.of(2026, 11, 28), LocalDate.of(2026, 12, 28)), requests)
        // November's data arrives after December is visible. Navigation must stay in December.
        compose.runOnIdle { loadedDate = requests.first() }
        compose.waitForIdle()
        assertEquals(LocalDate.of(2026, 12, 28), navigationDate)
        pager.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(LocalDate.of(2027, 1, 28), navigationDate)
        // Explicit date-picker navigation still wins, even if old data is delivered afterwards.
        compose.runOnIdle { navigationDate = LocalDate.of(2026, 11, 28); loadedDate = requests.last() }
        compose.waitForIdle()
        pager.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(LocalDate.of(2026, 12, 28), navigationDate)
    }

    @Test fun fullMonthNeighborsArePreparedBeforeTouchAndExternalDateJumpsWork() {
        val initial = LocalDate.of(2026, 10, 28)
        var selected by mutableStateOf(initial)
        val prepared = mutableSetOf<YearMonth>()
        val events = List(24) { sampleEvent("2026-01-01T09:00", EventRepeatRule.DAILY).copy(id = it + 1L) }
        compose.setContent {
            MaterialTheme {
                val state = remember(selected) {
                    val grid = buildMonthGrid(selected, WeekStartDay.MONDAY)
                    HomeUiState(selectedDate = selected, visibleEvents = events,
                        monthInstances = expandEventsForRange(events, grid.first().first(), grid.last().last()))
                }
                CalendarPager(selected, HomeViewMode.MONTH, WeekStartDay.MONDAY, { selected = it }) { date ->
                    DisposableEffect(YearMonth.from(date)) {
                        prepared += YearMonth.from(date)
                        onDispose { }
                    }
                    CalendarPeriodContent(state, date, { selected = it }, {})
                }
            }
        }
        compose.waitForIdle()
        assertTrue(prepared.containsAll(listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10), YearMonth.of(2026, 11))))
        val pager = compose.onNodeWithTag("calendar-pager")
        pager.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(initial.plusMonths(1), selected)
        pager.performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(initial, selected)
        // A new touch during settling must be accepted, and the pager must remain usable afterwards.
        compose.mainClock.autoAdvance = false
        pager.performTouchInput { swipeLeft(durationMillis = 160) }
        compose.mainClock.advanceTimeBy(32)
        pager.performTouchInput { down(center); moveBy(Offset(100f, 0f)); up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val afterInterruption = selected
        pager.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(afterInterruption.plusMonths(1), selected)
        compose.runOnIdle { selected = LocalDate.of(2024, 2, 29) }
        compose.waitForIdle()
        pager.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(LocalDate.of(2024, 3, 29), selected)
    }

    @Test fun homeOnlyComposesVisibleAgendaCardsAndCanScrollToTheLastOne() {
        val date = LocalDate.of(2026, 10, 28)
        val instances = List(400) {
            val event = sampleEvent("2026-10-28T09:00").copy(id = it + 1L, title = "日程-$it")
            CalendarEventInstance(event, date, event.start, event.end)
        }
        compose.setContent {
            MaterialTheme {
                Box(Modifier.height(400.dp)) {
                    HomeCalendarBody(HomeUiState(selectedDate = date, selectedDateInstances = instances), null,
                        onDateChange = {}, onModeChange = {}, onOpenDetail = {}, onCreate = {})
                }
            }
        }
        compose.onNodeWithText("日程-399").assertDoesNotExist()
        compose.onNodeWithTag("home-list").performScrollToKey("event-400-$date")
        compose.onNodeWithText("日程-399").assertIsDisplayed()
        assertTrue(compose.onAllNodes(hasText("日程-", substring = true)).fetchSemanticsNodes().size < 12)
    }
}
