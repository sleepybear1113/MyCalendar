package cn.sleepystar.mycalendar

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.sleepystar.mycalendar.data.model.AppSettings
import cn.sleepystar.mycalendar.ui.navigation.CalendarAppRoot
import cn.sleepystar.mycalendar.ui.theme.MyCalendarTheme

class MainActivity : ComponentActivity() {
    private var currentIntent by mutableStateOf(Intent())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppContainer.init(applicationContext)
        currentIntent = intent
        setContent {
            val app = AppContainer.instance ?: return@setContent
            val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val effectiveSettings = remember(settings) { settings }
            MyCalendarTheme(settings = effectiveSettings) {
                CalendarAppRoot(
                    activity = this,
                    app = app,
                    startIntent = currentIntent,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        currentIntent = intent
    }

    companion object {
        private const val APP_SCHEME = "mycalendar"

        fun createDeepLinkIntent(context: Context, route: String): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("$APP_SCHEME://$route"), context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        fun parseRoute(intent: Intent?): String? {
            val data = intent?.data ?: return null
            if (data.scheme != APP_SCHEME) return null
            return buildString {
                append(data.host.orEmpty())
                if (data.path?.isNotBlank() == true) append(data.path)
                if (!data.query.isNullOrBlank()) append("?").append(data.query)
            }.trimStart('/')
        }
    }
}