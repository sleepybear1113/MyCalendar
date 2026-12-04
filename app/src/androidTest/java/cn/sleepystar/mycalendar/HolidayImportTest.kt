package cn.sleepystar.mycalendar

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cn.sleepystar.mycalendar.data.local.AppDatabase
import cn.sleepystar.mycalendar.data.model.HolidayType
import cn.sleepystar.mycalendar.data.provider.HolidayFeedParser
import cn.sleepystar.mycalendar.data.repository.HolidayRepository
import cn.sleepystar.mycalendar.data.repository.toEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class HolidayImportTest {
    @Test fun validatesBothFeedsAndDeletesOnlyItsSource() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val repository = HolidayRepository(context, db)
        try {
            val a = HolidayFeedParser.parse("https://test.invalid/a", """{"days":[{"date":"2026-05-09","name":"补班","isOffDay":false}]}""")
            val b = HolidayFeedParser.parse("https://test.invalid/b", """{"code":0,"holiday":{"05-09":{"date":"2026-05-09","name":"休假","holiday":true}}}""")
            val date = LocalDate.parse("2026-05-09")
            val eventId = db.eventDao().insertEvent(sampleEvent().toEntity())
            repository.import(a)
            repository.import(b)
            assertEquals(HolidayType.HOLIDAY, repository.getRange(date, date).single().holidayType)
            repository.deleteSource(b.url)
            assertEquals(HolidayType.WORKDAY, repository.getRange(date, date).single().holidayType)
            repository.deleteSource(a.url)
            assertEquals(HolidayType.NONE, repository.getRange(date, date).single().holidayType)
            assertNotNull(db.eventDao().getByIdOnce(eventId))
            assertTrue(runCatching { HolidayFeedParser.parse("https://test.invalid", """{"days":[]}""") }.isFailure)
            assertTrue(runCatching { HolidayFeedParser.parse("https://test.invalid", """{"days":[{"date":"2026-02-30","name":"坏日期","isOffDay":true}]}""") }.isFailure)
            assertTrue(runCatching { HolidayFeedParser.parse("https://test.invalid", """{"code":-1,"holiday":{}}""") }.isFailure)
        } finally { db.close() }
    }
}
