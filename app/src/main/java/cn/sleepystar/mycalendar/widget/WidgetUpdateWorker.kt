package cn.sleepystar.mycalendar.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Compatibility only: drain work queued by old releases without creating more WorkManager jobs. */
class WidgetUpdateWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val action = inputData.getString("action")
        val deleted = inputData.getIntArray("deleted") ?: intArrayOf()
        if (action == null && deleted.isEmpty()) {
            // Old refresh backlogs should drain immediately, not each wait for a full render.
            CalendarWidgetProvider.requestUpdate(applicationContext)
        } else {
            WidgetUpdateCoordinator.update(applicationContext, action, inputData.getInt("widgetId", 0), deleted)
        }
        return Result.success()
    }
}
