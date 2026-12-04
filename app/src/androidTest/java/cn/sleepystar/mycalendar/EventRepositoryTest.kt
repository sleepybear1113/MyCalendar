package cn.sleepystar.mycalendar

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cn.sleepystar.mycalendar.data.local.AppDatabase
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.data.repository.AppSettingsRepository
import cn.sleepystar.mycalendar.data.repository.EventRepository
import cn.sleepystar.mycalendar.reminder.ReminderScheduler
import cn.sleepystar.mycalendar.system.SystemCalendarDataSource
import cn.sleepystar.mycalendar.util.expandEventsForRange
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class EventRepositoryTest {
    @Test fun singleEditThenFollowingSplitAndUndoKeepExceptionsAndHistory() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val settings = AppSettingsRepository(context)
        val old = settings.getCurrent()
        settings.updateWriteSystemCalendarEnabled(false)
        settings.updateNotificationsEnabled(false)
        val repo = EventRepository(context, db, settings, SystemCalendarDataSource(context), ReminderScheduler(context))
        try {
            val originalId = repo.saveChange(sampleEvent(repeat = EventRepeatRule.DAILY), EventChangeScope.ALL, null).eventId
            val original = repo.getEvent(originalId)!!
            val third = LocalDate.parse("2026-01-03")
            val replacement = original.copy(title = "仅第三次", start = third.atTime(11, 0), end = third.atTime(12, 0))
            val replacementId = repo.saveChange(replacement, EventChangeScope.THIS_OCCURRENCE, third).eventId
            assertTrue(third in repo.getEvent(originalId)!!.excludedDates)
            assertEquals(originalId, repo.getEvent(replacementId)!!.parentEventId)
            val second = LocalDate.parse("2026-01-02")
            val followingId = repo.saveChange(repo.getEvent(originalId)!!.copy(title = "后续", start = second.atTime(9, 0), end = second.atTime(10, 0)), EventChangeScope.THIS_AND_FOLLOWING, second).eventId
            assertEquals(LocalDate.parse("2026-01-01"), repo.getEvent(originalId)!!.repeatUntil)
            assertEquals(followingId, repo.getEvent(replacementId)!!.parentEventId)
            assertTrue(third in repo.getEvent(followingId)!!.excludedDates)
            val instances = expandEventsForRange(repo.getAllEvents(), LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-04"))
            assertEquals(4, instances.size)
            assertEquals("仅第三次", instances.single { it.occurrenceDate == third }.title)
            val receipt = repo.deleteChange(followingId, EventChangeScope.ALL, second)
            assertEquals(1, repo.getAllEvents().size)
            repo.undoDelete(receipt)
            assertEquals(3, repo.getAllEvents().size)
            assertEquals(4, expandEventsForRange(repo.getAllEvents(), LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-04")).size)
        } finally {
            db.close()
            settings.updateWriteSystemCalendarEnabled(old.writeSystemCalendarEnabled)
            settings.updateNotificationsEnabled(old.notificationsEnabled)
        }
    }
}
