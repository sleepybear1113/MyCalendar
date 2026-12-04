package cn.sleepystar.mycalendar.ui.navigation

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.datastore.preferences.core.edit
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import cn.sleepystar.mycalendar.CalendarAppContainer
import cn.sleepystar.mycalendar.MainActivity
import cn.sleepystar.mycalendar.ui.screens.AgendaScreen
import cn.sleepystar.mycalendar.ui.screens.EditEventScreen
import cn.sleepystar.mycalendar.ui.screens.EventDetailScreen
import cn.sleepystar.mycalendar.ui.screens.HomeScreen
import cn.sleepystar.mycalendar.ui.screens.SettingsScreen
import cn.sleepystar.mycalendar.ui.screens.WidgetConfigScreen
import java.time.LocalDate

private data class BottomTab(val route: String, val label: String)

@Composable
fun CalendarAppRoot(
    activity: ComponentActivity,
    app: CalendarAppContainer,
    startIntent: Intent,
) {
    val navController = rememberNavController()
    val tabs = remember { listOf(BottomTab("home", "日历"), BottomTab("agenda", "日程"), BottomTab("settings", "设置")) }
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route
    val showBottomBar = currentRoute?.substringBefore('?') in setOf("home", "agenda", "settings")
    val goBackOrHome = {
        if (!navController.popBackStack()) {
            navController.navigate("home") { launchSingleTop = true }
        }
    }

    LaunchedEffect(startIntent) {
        MainActivity.parseRoute(startIntent)?.let { route ->
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        // 外层只负责底部导航，不做系统栏 inset 传导；状态栏由各页面的 TopAppBar 自己处理，
        // 否则状态栏到顶栏按钮之间会出现双重空白。
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        val selected = currentRoute?.startsWith(tab.route) == true
                        NavigationBarItem(
                            colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                                selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
                            ),
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    launchSingleTop = true
                                    restoreState = true
                                    popUpTo("home") { saveState = true }
                                }
                            },
                            icon = { Text(tab.label.first().toString()) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(navController = navController, startDestination = "home", modifier = androidx.compose.ui.Modifier.padding(padding)) {
            composable(
                route = "home?date={date}",
                arguments = listOf(
                    navArgument("date") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val initialDate = entry.arguments?.getString("date")?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                HomeScreen(
                    app = app,
                    initialSelectedDate = initialDate,
                    onOpenAgenda = { navController.navigate("agenda") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenWidgetConfig = { widgetId -> navController.navigate("widget/config/$widgetId") },
                    onOpenDetail = { eventId, occurrence -> navController.navigate(detailRoute(eventId, occurrence)) },
                    onOpenEdit = { eventId, selectedDate -> navController.navigate(editRoute(eventId, selectedDate)) },
                )
            }
            composable("agenda") {
                AgendaScreen(
                    app = app,
                    onBack = goBackOrHome,
                    onOpenDetail = { eventId, occurrence -> navController.navigate(detailRoute(eventId, occurrence)) },
                    onOpenEdit = { eventId, selectedDate -> navController.navigate(editRoute(eventId, selectedDate)) },
                )
            }
            composable("settings") {
                SettingsScreen(
                    app = app,
                    onBack = goBackOrHome,
                    onOpenWidgetConfig = { widgetId -> navController.navigate("widget/config/$widgetId") },
                )
            }
            composable(
                route = "event/detail/{eventId}?occurrenceDate={occurrenceDate}",
                arguments = listOf(
                    navArgument("eventId") { type = NavType.LongType },
                    navArgument("occurrenceDate") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val eventId = entry.arguments?.getLong("eventId") ?: 0L
                val occurrenceDate = entry.arguments?.getString("occurrenceDate")?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                EventDetailScreen(
                    app = app,
                    eventId = eventId,
                    occurrenceDate = occurrenceDate,
                    onBack = { navController.popBackStack() },
                    onEdit = { id, date -> navController.navigate(editRoute(id, date)) },
                )
            }
            composable(
                route = "event/edit?eventId={eventId}&selectedDate={selectedDate}",
                arguments = listOf(
                    navArgument("eventId") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("selectedDate") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val eventId = entry.arguments?.getLong("eventId")?.takeIf { it != 0L }
                val selectedDate = entry.arguments?.getString("selectedDate")?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                EditEventScreen(
                    app = app,
                    eventId = eventId,
                    selectedDate = selectedDate,
                    onBack = { navController.popBackStack() },
                    onDone = { savedId ->
                        navController.popBackStack()
                        if (navController.currentDestination?.route?.startsWith("event/detail/") == true) {
                            navController.popBackStack()
                            navController.navigate(detailRoute(savedId, null))
                        }
                    },
                )
            }
            composable(
                route = "widget/config/{widgetId}",
                arguments = listOf(navArgument("widgetId") { type = NavType.IntType }),
            ) { entry ->
                val widgetId = entry.arguments?.getInt("widgetId") ?: 0
                WidgetConfigScreen(
                    app = app,
                    widgetId = widgetId,
                    onDone = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

private fun detailRoute(eventId: Long, occurrenceDate: LocalDate?): String =
    "event/detail/$eventId?occurrenceDate=${occurrenceDate?.toString().orEmpty()}"

private fun editRoute(eventId: Long?, selectedDate: LocalDate?): String =
    "event/edit?eventId=${eventId ?: 0L}&selectedDate=${selectedDate?.toString().orEmpty()}"
