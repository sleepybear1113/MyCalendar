package cn.sleepystar.mycalendar.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import cn.sleepystar.mycalendar.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Short, event-driven updates. No WorkManager component toggling from widget callbacks. */
internal object WidgetUpdateCoordinator {
    private val commands = Mutex()
    private val revision = AtomicLong()
    private val pending = AtomicInteger()
    val generation: Long get() = revision.get()
    val isIdle: Boolean get() = pending.get() == 0

    suspend fun update(context: Context, action: String? = null, widgetId: Int = 0,
        deleted: IntArray = intArrayOf(), force: IntArray = intArrayOf()) {
        pending.incrementAndGet()
        try {
            // The caller starts undispatched: acquire this fair mutex in broadcast arrival order.
            val ticket = commands.withLock {
                withContext(Dispatchers.Default) {
                    AppContainer.init(context)
                    val repo = requireNotNull(AppContainer.instance).calendarRepository
                    val state = WidgetRenderState(context)
                    state.invalidate(force)
                    if (action != null || deleted.isNotEmpty()) {
                        val ids = AppWidgetManager.getInstance(context)
                            .getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))
                        deleted.filter { it !in ids }.forEach { repo.deleteWidgetConfig(it) }
                        if (widgetId in ids && action != null) {
                            val config = repo.getWidgetConfig(widgetId) ?: defaultWidgetConfig(widgetId)
                            val current = config.displayedMonth ?: LocalDate.now()
                            val month = when (action) {
                                CalendarWidgetProvider.ACTION_PREVIOUS_MONTH -> current.minusMonths(1).withDayOfMonth(1)
                                CalendarWidgetProvider.ACTION_NEXT_MONTH -> current.plusMonths(1).withDayOfMonth(1)
                                CalendarWidgetProvider.ACTION_TODAY -> null
                                else -> return@withContext revision.incrementAndGet()
                            }
                            repo.upsertWidgetConfig(config.copy(displayedMonth = month,
                                updatedAtEpochMillis = System.currentTimeMillis()), notifyWidgets = false)
                        }
                    }
                    revision.incrementAndGet()
                }
            }
            delay(250)
            if (ticket == revision.get()) WidgetRenderer.update(context) { ticket == revision.get() }
        } finally { pending.decrementAndGet() }
    }
}
