package cn.sleepystar.mycalendar.system

import android.provider.CalendarContract.Instances

import android.content.ContentUris
import android.provider.CalendarContract
import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.util.displayEndDate
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

internal fun SystemCalendarDataSource.queryInstances(start: LocalDate, end: LocalDate): List<CalendarEvent> {
    val uri = Instances.CONTENT_URI.buildUpon().also {
        ContentUris.appendId(it, start.minusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        ContentUris.appendId(it, end.plusDays(2).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }.build()
    val projection = arrayOf(Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.EVENT_COLOR,
        Instances.EVENT_LOCATION, Instances.DESCRIPTION, Instances.CALENDAR_ID, Instances.RRULE, Instances.RDATE, Instances.CALENDAR_ACCESS_LEVEL,
        Instances.ORIGINAL_ID, Instances.ORIGINAL_INSTANCE_TIME)
    val externalCalendars = calendars().getOrThrow().filter { it.accountType !in setOf("LOCAL", "com.android.calendar") }.map { it.id }.toSet()
    return resolver.query(uri, projection, null, null, "${Instances.BEGIN} ASC")?.use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val providerId = cursor.getLong(0)
                val allDay = cursor.getInt(4) == 1
                val zone = if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()
                val begin = Instant.ofEpochMilli(cursor.getLong(2)).atZone(zone).toLocalDateTime()
                val finish = Instant.ofEpochMilli(cursor.getLong(3)).atZone(zone).toLocalDateTime()
                if (begin.toLocalDate() > end || cn.sleepystar.mycalendar.util.displayEndDate(begin, finish, allDay) < start) continue
                val reminder = resolver.query(CalendarContract.Reminders.CONTENT_URI,
                    arrayOf(CalendarContract.Reminders.MINUTES), "event_id=? AND method=?",
                    arrayOf(providerId.toString(), CalendarContract.Reminders.METHOD_ALERT.toString()), "minutes ASC")
                    ?.use { if (it.moveToFirst()) it.getInt(0) else null }
                add(CalendarEvent(
                    id = -1L - ((providerId * 31 + cursor.getLong(2)).and(Long.MAX_VALUE)),
                    title = cursor.getString(1)?.ifBlank { "未命名事件" } ?: "未命名事件",
                    description = cursor.getString(7).orEmpty(), location = cursor.getString(6), start = begin, end = finish,
                    allDay = allDay, colorArgb = cursor.getInt(5).takeIf { it != 0 } ?: 0xFF1D4ED8.toInt(),
                    kind = EventKind.NORMAL, repeatRule = EventRepeatRule.NONE, sourceType = if (cursor.getLong(8) in externalCalendars) EventSourceType.THIRD_PARTY_IMPORTED else EventSourceType.SYSTEM_IMPORTED,
                    readOnly = cursor.getInt(11) < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                    systemEventId = providerId, reminderMinute = reminder, remindSystemCalendar = reminder != null,
                    remindInApp = false, excludedDates = emptySet(), createdAtEpochMillis = 0, updatedAtEpochMillis = 0,
                    systemCalendarId = cursor.getLong(8), systemRRule = cursor.getString(9), systemRDate = cursor.getString(10),
                    parentEventId = if (cursor.isNull(12)) null else cursor.getLong(12),
                    systemOriginalStart = if (cursor.isNull(13)) begin else Instant.ofEpochMilli(cursor.getLong(13)).atZone(zone).toLocalDateTime(), syncState = EventSyncState.SYNCED,
                    allDayReminderTime = java.time.LocalTime.MIDNIGHT,
                ))
            }
        }
    } ?: error("系统日历读取失败，已保留上次缓存")
}
