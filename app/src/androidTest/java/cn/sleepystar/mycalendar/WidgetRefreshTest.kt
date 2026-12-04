package cn.sleepystar.mycalendar

import android.Manifest
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.widget.RemoteViews
import androidx.test.platform.app.InstrumentationRegistry
import cn.sleepystar.mycalendar.widget.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

class WidgetRefreshTest {
    @Test fun duplicateRefreshDoesNotReachHostAndRapidNavigationPreservesEveryClick() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        AppContainer.init(context)
        val app = requireNotNull(AppContainer.instance)
        val updates = AtomicInteger()
        var hostedView: AppWidgetHostView? = null
        val host = object : AppWidgetHost(context, 62841) {
            override fun onCreateView(context: Context, appWidgetId: Int, info: AppWidgetProviderInfo): AppWidgetHostView =
                object : AppWidgetHostView(context) {
                    override fun updateAppWidget(views: RemoteViews?) {
                        super.updateAppWidget(views)
                        if (views != null) updates.incrementAndGet()
                    }
                }
        }
        val manager = AppWidgetManager.getInstance(context)
        val id = host.allocateAppWidgetId()
        val old = app.settingsRepository.getCurrent()
        try {
            app.settingsRepository.updateReadSystemCalendarEnabled(false)
            instrumentation.uiAutomation.adoptShellPermissionIdentity(Manifest.permission.BIND_APPWIDGET)
            assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(context, CalendarWidgetProvider::class.java)))
            instrumentation.runOnMainSync {
                host.startListening()
                hostedView = host.createView(context, id, manager.getAppWidgetInfo(id))
            }
            await { updates.get() > 0 && WidgetUpdateCoordinator.isIdle }
            awaitQuiet()
            val baseline = updates.get()
            val generation = WidgetUpdateCoordinator.generation
            repeat(20) { CalendarWidgetProvider.requestUpdate(context) }
            await { WidgetUpdateCoordinator.generation >= generation + 20 && WidgetUpdateCoordinator.isIdle }
            awaitQuiet()
            assertEquals("No duplicate RemoteViews should be sent to the host", baseline, updates.get())

            val initial = LocalDate.now().withDayOfMonth(1)
            fun action(name: String) = context.sendBroadcast(Intent(context, CalendarWidgetProvider::class.java)
                .setAction(name).putExtra(CalendarWidgetProvider.EXTRA_WIDGET_ID, id))
            val beforeActions = WidgetUpdateCoordinator.generation
            repeat(3) { action(CalendarWidgetProvider.ACTION_NEXT_MONTH) }
            action(CalendarWidgetProvider.ACTION_PREVIOUS_MONTH)
            await { WidgetUpdateCoordinator.generation >= beforeActions + 4 && WidgetUpdateCoordinator.isIdle }
            assertEquals(initial.plusMonths(2), app.calendarRepository.getWidgetConfig(id)?.displayedMonth)
            assertTrue("Changed month must reach the host", updates.get() > baseline)

            val beforeSize = updates.get()
            manager.updateAppWidgetOptions(id, Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 320)
            })
            await { updates.get() > beforeSize && WidgetUpdateCoordinator.isIdle }
            val resized = updates.get()
            val beforeOptions = WidgetUpdateCoordinator.generation
            repeat(5) { CalendarWidgetProvider().onAppWidgetOptionsChanged(context, manager, id, manager.getAppWidgetOptions(id)) }
            await { WidgetUpdateCoordinator.generation >= beforeOptions + 5 && WidgetUpdateCoordinator.isIdle }
            awaitQuiet()
            assertEquals("Same-size notifications must not keep redrawing", resized, updates.get())

            // Saving appearance must publish directly, without waiting for a refresh broadcast.
            val config = requireNotNull(app.calendarRepository.getWidgetConfig(id))
            app.calendarRepository.upsertWidgetConfig(config.copy(transparency = 100), notifyWidgets = false)
            WidgetRenderer.updateConfigured(context, app, id)
            await { updates.get() > resized }
            instrumentation.runOnMainSync {
                val root = requireNotNull(hostedView).findViewById<View>(R.id.widget_root_month)
                assertEquals(0, (root.background as ColorDrawable).color ushr 24)
            }
            val afterSave = updates.get()
            WidgetRenderer.updateConfigured(context, app, id)
            await { updates.get() > afterSave }
        } finally {
            host.stopListening()
            host.deleteAppWidgetId(id)
            app.calendarRepository.deleteWidgetConfig(id)
            app.settingsRepository.updateReadSystemCalendarEnabled(old.readSystemCalendarEnabled)
            instrumentation.uiAutomation.dropShellPermissionIdentity()
        }
    }

    @Test fun failedPublishIsRetriedAndSuccessfulFingerprintSurvivesNewStateInstance() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val state = WidgetRenderState(context)
        val id = 987653
        state.invalidate(intArrayOf(id))
        try {
            runCatching { state.publishIfChanged(id, "same") { error("Host unavailable") } }
            var publishes = 0
            assertTrue(state.publishIfChanged(id, "same") { publishes++ })
            repeat(20) { assertFalse(WidgetRenderState(context).publishIfChanged(id, "same") { publishes++ }) }
            assertEquals(1, publishes)
            assertTrue(state.publishIfChanged(id, "new content") { publishes++ })
            assertEquals(2, publishes)
        } finally { state.invalidate(intArrayOf(id)) }
    }

    private fun awaitQuiet() {
        var last = WidgetUpdateCoordinator.generation
        var quietSince = SystemClock.elapsedRealtime()
        await {
            val current = WidgetUpdateCoordinator.generation
            if (current != last || !WidgetUpdateCoordinator.isIdle) quietSince = SystemClock.elapsedRealtime()
            last = current
            SystemClock.elapsedRealtime() - quietSince >= 2_000
        }
    }

    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 30_000
        while (!condition() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(100)
        assertTrue("Background widget work did not settle", condition())
        // Deliver already queued host callbacks before measuring the next stage.
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }
}
