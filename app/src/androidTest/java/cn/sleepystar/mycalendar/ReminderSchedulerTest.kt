package cn.sleepystar.mycalendar

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cn.sleepystar.mycalendar.reminder.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class ReminderSchedulerTest {
    @Test fun alarmsWithCollidingLegacyIdsCanBeCancelledIndependently() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.executeShellCommand(
            "pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS",
        ).use { descriptor -> java.io.FileInputStream(descriptor.fileDescriptor).use { it.readBytes() } }
        val scheduler = ReminderScheduler(context)
        val first = sampleEvent(LocalDateTime.now().plusHours(1).withSecond(0).withNano(0).toString()).copy(id = 987654L, remindInApp = true, reminderMinute = 0)
        val second = first.copy(id = first.id + 4_294_967_296L)
        fun pending(id: Long) = PendingIntent.getBroadcast(context, 0,
            Intent(context, AlarmReceiver::class.java).setAction(ACTION_REMIND).setData(Uri.parse("mycalendar://reminders/$id")),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        try {
            scheduler.scheduleEvent(first); scheduler.scheduleEvent(second)
            assertNotNull(pending(first.id)); assertNotNull(pending(second.id))
            scheduler.cancelForEvent(first.id)
            assertNull(pending(first.id)); assertNotNull(pending(second.id))
        } finally {
            scheduler.cancelForEvent(first.id); scheduler.cancelForEvent(second.id)
        }
    }
}
