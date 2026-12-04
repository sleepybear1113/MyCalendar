package cn.sleepystar.mycalendar

import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.system.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class SystemCalendarIntegrationTest {
    private fun withCalendar(test: (SystemCalendarDataSource, Long) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        listOf("android.permission.READ_CALENDAR", "android.permission.WRITE_CALENDAR").forEach { permission ->
            instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} $permission").use { descriptor ->
                java.io.FileInputStream(descriptor.fileDescriptor).use { it.readBytes() }
            }
        }
        val uri = CalendarContract.Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, "mycalendar-integration-tests")
            .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL).build()
        val values = ContentValues().apply {
            put(CalendarContract.Calendars.ACCOUNT_NAME, "mycalendar-integration-tests")
            put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(CalendarContract.Calendars.NAME, "MyCalendar integration tests")
            put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, "MyCalendar integration tests")
            put(CalendarContract.Calendars.OWNER_ACCOUNT, "mycalendar-integration-tests")
            put(CalendarContract.Calendars.CALENDAR_COLOR, 0xFF6750A4.toInt())
            put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
            put(CalendarContract.Calendars.VISIBLE, 1)
            put(CalendarContract.Calendars.SYNC_EVENTS, 1)
        }
        val inserted = context.contentResolver.insert(uri, values)!!
        val id = ContentUris.parseId(inserted)
        try { test(SystemCalendarDataSource(context), id) }
        finally { context.contentResolver.delete(ContentUris.withAppendedId(uri, id), null, null) }
    }

    @Test fun recurringWriteSingleExceptionAndFollowingSplitRoundTrip() = withCalendar { provider, calendar ->
        val first = LocalDate.parse("2026-01-01")
        val last = LocalDate.parse("2026-01-05")
        val event = sampleEvent(repeat = EventRepeatRule.DAILY).copy(systemCalendarId = calendar,
            repeatUntil = last, excludedDates = setOf(first.plusDays(1)))
        provider.saveEvent(event).getOrThrow()
        fun query() = provider.loadEvents(first, last).getOrThrow().filter { it.systemCalendarId == calendar }
        fun byDay(day: Int): CalendarEvent {
            val events = query()
            val rows = provider.resolver.query(CalendarContract.Events.CONTENT_URI, arrayOf("_id", "title", "dtstart", "dtend", "duration", "rrule", "exdate", "original_id", "originalInstanceTime", "deleted", "eventStatus", "lastDate"), "calendar_id=?", arrayOf(calendar.toString()), null)?.use { cursor ->
                buildList { while (cursor.moveToNext()) add((0 until cursor.columnCount).joinToString { "${cursor.getColumnName(it)}=${cursor.getString(it)}" }) }
            }
            return events.firstOrNull { it.start.dayOfMonth == day } ?: error("No day $day in ${events.map { "${it.title}: ${it.start}..${it.end} provider=${it.systemEventId} parent=${it.parentEventId}" }}; raw=$rows")
        }
        assertEquals(listOf(1,3,4,5), query().map { it.start.dayOfMonth })
        val third = byDay(3)
        provider.changeImported(third, third.copy(title = "single edit", start = third.start.plusHours(2), end = third.end.plusHours(2)), EventChangeScope.THIS_OCCURRENCE).getOrThrow()
        assertEquals("single edit", byDay(3).title)
        val exception = byDay(3)
        provider.changeImported(exception, exception.copy(title = "single edited twice"), EventChangeScope.THIS_OCCURRENCE).getOrThrow()
        assertEquals("single edited twice", byDay(3).title)
        val fourth = byDay(4)
        provider.changeImported(fourth, fourth.copy(title = "following", start = fourth.start.plusHours(1), end = fourth.end.plusHours(1)), EventChangeScope.THIS_AND_FOLLOWING).getOrThrow()
        assertEquals(4, query().size)
        assertEquals(listOf("following", "following"), query().filter { it.start.dayOfMonth >= 4 }.map { it.title })
        val fifth = byDay(5)
        provider.changeImported(fifth, null, EventChangeScope.THIS_OCCURRENCE).getOrThrow()
        assertEquals(listOf(1,3,4), query().map { it.start.dayOfMonth })
    }

    @Test fun allDayRoundTripDoesNotAddAnExtraDate() = withCalendar { provider, calendar ->
        provider.saveEvent(sampleEvent("2026-05-01T00:00").copy(systemCalendarId = calendar, allDay = true,
            end = LocalDateTime.parse("2026-05-04T00:00"))).getOrThrow()
        val result = provider.loadEvents(LocalDate.parse("2026-05-01"), LocalDate.parse("2026-05-03")).getOrThrow().single { it.systemCalendarId == calendar }
        assertEquals(LocalDateTime.parse("2026-05-01T00:00"), result.start)
        assertEquals(LocalDateTime.parse("2026-05-04T00:00"), result.end)
        assertTrue(provider.loadEvents(LocalDate.parse("2026-05-04"), LocalDate.parse("2026-05-04")).getOrThrow().none { it.systemCalendarId == calendar })
    }

    @Test fun explicitMonthlyDayDoesNotExportPhantomAnchor() = withCalendar { provider, calendar ->
        provider.saveEvent(sampleEvent("2026-01-02T09:00", EventRepeatRule.MONTHLY).copy(systemCalendarId = calendar, repeatDay = 15)).getOrThrow()
        val result = provider.loadEvents(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-02-28")).getOrThrow().filter { it.systemCalendarId == calendar }
        assertEquals(listOf("2026-01-15", "2026-02-15"), result.map { it.start.toLocalDate().toString() })
    }

    @Test fun countWithMonthlyDateConditionsKeepsOriginalFinalOccurrenceAfterSplit() = withCalendar { provider, calendar ->
        provider.saveEvent(sampleEvent("2026-01-31T09:00").copy(systemCalendarId = calendar,
            systemRRule = "FREQ=MONTHLY;BYMONTHDAY=31;COUNT=4")).getOrThrow()
        fun query() = provider.loadEvents(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")).getOrThrow().filter { it.systemCalendarId == calendar }
        assertEquals(listOf(1,3,5,7), query().map { it.start.monthValue })
        val third = query()[2]
        provider.changeImported(third, third.copy(title = "remaining two", start = third.start.plusHours(1), end = third.end.plusHours(1)), EventChangeScope.THIS_AND_FOLLOWING).getOrThrow()
        assertEquals(listOf(1,3,5,7), query().map { it.start.monthValue })
        assertEquals(listOf(9,9,10,10), query().map { it.start.hour })
    }

    @Test fun lunarAllDayAndLastDayProviderDatesMatchLocalEngine() = withCalendar { provider, calendar ->
        val event = sampleEvent("2025-01-29T00:00", EventRepeatRule.LUNAR_MONTHLY_FROM_END).copy(
            allDay = true, end = LocalDateTime.parse("2025-01-30T00:00"), repeatDay = 1, systemCalendarId = calendar)
        provider.saveEvent(event).getOrThrow()
        val start = LocalDate.parse("2025-01-29")
        val end = LocalDate.parse("2026-02-16")
        val expected = cn.sleepystar.mycalendar.util.occurrenceDates(event, start, end)
        val actual = provider.loadEvents(start, end).getOrThrow().filter { it.systemCalendarId == calendar }
        assertEquals(13, expected.size)
        assertEquals(expected, actual.map { it.start.toLocalDate() })
        assertTrue(actual.all { java.time.Duration.between(it.start, it.end).toDays() == 1L })
    }

    @Test fun futureExceptionSurvivesSplitAndWholeSeriesLoadsMaster() = withCalendar { provider, calendar ->
        val event = sampleEvent(repeat = EventRepeatRule.DAILY).copy(systemCalendarId = calendar, repeatUntil = LocalDate.parse("2026-01-06"))
        provider.saveEvent(event).getOrThrow()
        fun query() = provider.loadEvents(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-06")).getOrThrow().filter { it.systemCalendarId == calendar }
        val fifth = query()[4]
        provider.changeImported(fifth, fifth.copy(title = "future exception"), EventChangeScope.THIS_OCCURRENCE).getOrThrow()
        val fourth = query().single { it.start.dayOfMonth == 4 }
        provider.changeImported(fourth, fourth.copy(title = "new series"), EventChangeScope.THIS_AND_FOLLOWING).getOrThrow()
        assertEquals(6, query().size)
        val exception = query().single { it.start.dayOfMonth == 5 }
        assertEquals("future exception", exception.title)
        val master = provider.loadSeriesForEdit(exception)
        assertEquals("new series", master.title)
        assertEquals(4, master.start.dayOfMonth)
        provider.changeImported(exception, exception.copy(title = "from exception", systemRRule = master.systemRRule), EventChangeScope.THIS_AND_FOLLOWING).getOrThrow()
        assertEquals(6, query().size)
        assertEquals(listOf("from exception", "from exception"), query().filter { it.start.dayOfMonth >= 5 }.map { it.title })
        provider.changeImported(query().single { it.start.dayOfMonth == 5 }, null, EventChangeScope.ALL).getOrThrow()
        assertEquals(listOf(1,2,3,4), query().map { it.start.dayOfMonth })
    }
}
