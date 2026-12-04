package cn.sleepystar.mycalendar.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.sleepystar.mycalendar.data.model.AppSettings
import cn.sleepystar.mycalendar.AppContainer
import cn.sleepystar.mycalendar.ui.screens.WidgetConfigScreen
import cn.sleepystar.mycalendar.ui.theme.MyCalendarTheme

class WidgetConfigActivity : androidx.activity.ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val result = Intent().apply { putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId) }
        setResult(RESULT_CANCELED, result)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        AppContainer.init(applicationContext)
        setContent {
            val app = AppContainer.instance ?: return@setContent
            val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            MyCalendarTheme(settings) {
            WidgetConfigScreen(
                app = app,
                widgetId = widgetId,
                onDone = {
                    setResult(RESULT_OK, result)
                    finish()
                },
                onBack = { finish() },
            )
            }
        }
    }
}
