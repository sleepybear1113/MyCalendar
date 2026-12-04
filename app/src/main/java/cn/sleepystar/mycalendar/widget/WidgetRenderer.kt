package cn.sleepystar.mycalendar.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import cn.sleepystar.mycalendar.AppContainer
import cn.sleepystar.mycalendar.CalendarAppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object WidgetRenderer {
    private val mutex = Mutex()

    suspend fun update(context: Context, isCurrent: () -> Boolean) = withContext(Dispatchers.Default) {
        val app = requireNotNull(AppContainer.instance)
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))
        mutex.withLock { WidgetRenderState(context).retain(ids.toSet()) }
        for (id in ids) {
            if (!isCurrent()) return@withContext
            // Never hold the rendering lock across potentially slow external Provider calls.
            syncWidgetSystemEvents(app, id)
            mutex.withLock {
                if (!isCurrent()) return@withLock
                // Re-read the latest saved appearance after sync; don't overwrite a newer save.
                val snapshot = loadWidgetSnapshot(context, app, id)
                val jobContext = currentCoroutineContext()
                jobContext.ensureActive()
                if (!isCurrent()) return@withLock
                val fingerprint = snapshot.fingerprint()
                val state = WidgetRenderState(context)
                if (state.isUnchanged(id, fingerprint)) return@withLock
                val views = buildRemoteViews(context, snapshot)
                jobContext.ensureActive()
                // Superseding a render is successful coalescing, not a failed legacy command.
                if (!isCurrent()) return@withLock
                state.publishIfChanged(id, fingerprint) {
                    manager.updateAppWidget(id, views)
                }
            }
        }
    }

    /** Save completes only after this widget's local snapshot has been sent to the desktop. */
    suspend fun updateConfigured(context: Context, app: CalendarAppContainer, widgetId: Int) = withContext(Dispatchers.Default) {
        mutex.withLock {
            val manager = AppWidgetManager.getInstance(context)
            check(manager.getAppWidgetInfo(widgetId) != null) { "这个小组件已被移除，请重新添加后配置" }
            val snapshot = loadWidgetSnapshot(context, app, widgetId)
            val views = buildRemoteViews(context, snapshot)
            currentCoroutineContext().ensureActive()
            // Explicit Save also repairs a host that lost its previous view; don't skip it by hash.
            WidgetRenderState(context).publishIfChanged(widgetId, snapshot.fingerprint(), force = true) {
                manager.updateAppWidget(widgetId, views)
            }
        }
    }
}
