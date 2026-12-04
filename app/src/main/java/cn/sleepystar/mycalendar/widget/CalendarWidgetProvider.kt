package cn.sleepystar.mycalendar.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

class CalendarWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateAsync(context, force = ids)
    }
    override fun onDeleted(context: Context, ids: IntArray) { updateAsync(context, deleted = ids) }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        updateAsync(context)
    }
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH, Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> updateAsync(context)
            ACTION_PREVIOUS_MONTH, ACTION_NEXT_MONTH, ACTION_TODAY -> updateAsync(context,
                action = intent.action, widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID))
            else -> super.onReceive(context, intent)
        }
    }

    private fun updateAsync(context: Context, action: String? = null, widgetId: Int = 0,
        deleted: IntArray = intArrayOf(), force: IntArray = intArrayOf()) {
        val result = goAsync()
        val finished = AtomicBoolean()
        fun finish() { if (finished.compareAndSet(false, true)) result?.finish() }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            // Also release the receiver if a platform provider call ignores coroutine cancellation.
            val watchdog = launch { delay(8_000); finish() }
            try {
                withTimeout(7_500) { WidgetUpdateCoordinator.update(context.applicationContext, action, widgetId, deleted, force) }
            } catch (e: CancellationException) {
                // Superseded rendering or time budget exhausted; keep the last successful image.
            } catch (e: Exception) {
                Log.w("CalendarWidget", "Widget update failed", e)
            } finally {
                finish()
                watchdog.cancel()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        const val ACTION_REFRESH = "cn.sleepystar.mycalendar.widget.ACTION_REFRESH"
        const val ACTION_PREVIOUS_MONTH = "cn.sleepystar.mycalendar.widget.ACTION_PREVIOUS_MONTH"
        const val ACTION_NEXT_MONTH = "cn.sleepystar.mycalendar.widget.ACTION_NEXT_MONTH"
        const val ACTION_TODAY = "cn.sleepystar.mycalendar.widget.ACTION_TODAY"
        const val EXTRA_WIDGET_ID = "extra_widget_id"
        fun requestUpdate(context: Context) {
            context.sendBroadcast(Intent(context, CalendarWidgetProvider::class.java).setAction(ACTION_REFRESH))
        }
    }
}
