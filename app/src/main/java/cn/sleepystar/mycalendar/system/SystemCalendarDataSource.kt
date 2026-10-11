package cn.sleepystar.mycalendar.system

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.data.model.EventKind
import cn.sleepystar.mycalendar.data.model.EventRepeatRule
import cn.sleepystar.mycalendar.data.model.EventSourceType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SystemCalendarDataSource(private val context: Context) {
    fun hasReadPermission(): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    fun hasWritePermission(): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun saveEvent(event: CalendarEvent): Long? {
        if (!hasWritePermission()) return null
        return runCatching {
            val values = event.toSystemCalendarValues()
            val existingId = event.systemEventId
            val savedEventId = if (existingId == null) {
                val calendarId = defaultWritableCalendarId() ?: return null
                values.put(CalendarContract.Events.CALENDAR_ID, calendarId)
                context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)?.lastPathSegment?.toLongOrNull()
            } else {
                val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingId)
                if (context.contentResolver.update(uri, values, null, null) > 0) existingId else null
            }
            // Mirror the in-app reminder into the system calendar only when the event asks for the
            // system-calendar channel; otherwise (null) clear any previously written alert.
            savedEventId?.also {
                syncSystemReminder(it, if (event.remindSystemCalendar) event.reminderMinute else null)
            }
        }.getOrNull()
    }

    private fun syncSystemReminder(eventId: Long, reminderMinute: Int?) {
        runCatching {
            // Replace the reminder each time so edits never leave a stale alert behind.
            context.contentResolver.delete(
                CalendarContract.Reminders.CONTENT_URI,
                "${CalendarContract.Reminders.EVENT_ID} = ?",
                arrayOf(eventId.toString()),
            )
            if (reminderMinute != null) {
                val values = ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, eventId)
                    put(CalendarContract.Reminders.MINUTES, reminderMinute)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                }
                context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, values)
            }
        }
    }

    fun deleteEvent(systemEventId: Long): Boolean {
        if (!hasWritePermission()) return false
        return runCatching {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, systemEventId)
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
    }

    fun loadEvents(start: LocalDate, end: LocalDate): List<CalendarEvent> {
        if (!hasReadPermission()) return emptyList()
        return try {
            queryEvents(start, end)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun queryEvents(start: LocalDate, end: LocalDate): List<CalendarEvent> {
        val zone = ZoneId.systemDefault()
        val startMillis = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, startMillis)
        ContentUris.appendId(builder, endMillis)
        val uri = builder.build()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_COLOR,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.CALENDAR_ID,
        )
        val thirdPartyCalendarIds = thirdPartyCalendarIds()
        val result = mutableListOf<CalendarEvent>()
        context.contentResolver.query(uri, projection, null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { cursor ->
            val eventIdIndex = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
            val titleIndex = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
            val beginIndex = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
            val endIndex = cursor.getColumnIndex(CalendarContract.Instances.END)
            val allDayIndex = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
            val colorIndex = cursor.getColumnIndex(CalendarContract.Instances.EVENT_COLOR)
            val locationIndex = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
            val descriptionIndex = cursor.getColumnIndex(CalendarContract.Instances.DESCRIPTION)
            val calendarIdIndex = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_ID)
            while (cursor.moveToNext()) {
                val begin = cursor.getLong(beginIndex)
                val endValue = cursor.getLong(endIndex)
                val allDay = cursor.getInt(allDayIndex) == 1
                val startDateTime = Instant.ofEpochMilli(begin).atZone(zone).toLocalDateTime()
                val endDateTime = Instant.ofEpochMilli(endValue).atZone(zone).toLocalDateTime()
                val normalizedStart = if (allDay) startDateTime.toLocalDate().atStartOfDay() else startDateTime
                val normalizedEnd = if (allDay) endDateTime.toLocalDate().atTime(23, 59) else endDateTime
                val systemEventId = cursor.getLong(eventIdIndex)
                val sourceType = if (cursor.getLong(calendarIdIndex) in thirdPartyCalendarIds) {
                    EventSourceType.THIRD_PARTY_IMPORTED
                } else {
                    EventSourceType.SYSTEM_IMPORTED
                }
                // Imported rows must never share Room IDs with locally-created events. Include the
                // instance start time so recurring instances also remain distinct in the cache.
                val stableInstanceId = -1L - ((systemEventId * 31 + begin).and(Long.MAX_VALUE))
                result += CalendarEvent(
                    id = stableInstanceId,
                    title = cursor.getString(titleIndex)?.ifBlank { "未命名事件" } ?: "未命名事件",
                    description = cursor.getString(descriptionIndex).orEmpty(),
                    location = cursor.getString(locationIndex),
                    start = normalizedStart,
                    end = normalizedEnd,
                    allDay = allDay,
                    colorArgb = cursor.getInt(colorIndex).takeIf { it != 0 } ?: 0xFF1D4ED8.toInt(),
                    kind = EventKind.NORMAL,
                    repeatRule = EventRepeatRule.NONE,
                    sourceType = sourceType,
                    readOnly = true,
                    systemEventId = systemEventId,
                    reminderMinute = null,
                    excludedDates = emptySet(),
                    createdAtEpochMillis = begin,
                    updatedAtEpochMillis = endValue,
                )
            }
        }
        return result
    }

    private fun defaultWritableCalendarId(): Long? {
        val projection = arrayOf(CalendarContract.Calendars._ID)
        val selection = "${CalendarContract.Calendars.VISIBLE} = 1 AND ${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val args = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())
        return context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            args,
            "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars._ID} ASC",
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
    }

    private fun CalendarEvent.toSystemCalendarValues(): ContentValues = ContentValues().apply {
        put(CalendarContract.Events.TITLE, title)
        put(CalendarContract.Events.DESCRIPTION, description)
        put(CalendarContract.Events.EVENT_LOCATION, location)
        put(CalendarContract.Events.DTSTART, start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        put(CalendarContract.Events.DTEND, end.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        put(CalendarContract.Events.ALL_DAY, if (allDay) 1 else 0)
        put(CalendarContract.Events.EVENT_TIMEZONE, ZoneId.systemDefault().id)
        put(CalendarContract.Events.EVENT_COLOR, colorArgb)
        put(CalendarContract.Events.RRULE, repeatRule.toSystemRRule())
    }

    private fun EventRepeatRule.toSystemRRule(): String? = when (this) {
        EventRepeatRule.NONE -> null
        EventRepeatRule.DAILY -> "FREQ=DAILY"
        EventRepeatRule.WEEKLY -> "FREQ=WEEKLY"
        EventRepeatRule.MONTHLY -> "FREQ=MONTHLY"
        EventRepeatRule.YEARLY -> "FREQ=YEARLY"
    }

    private fun thirdPartyCalendarIds(): Set<Long> {
        val projection = arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.ACCOUNT_TYPE)
        return context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, projection, null, null, null)?.use { cursor ->
            buildSet {
                val idIndex = cursor.getColumnIndex(CalendarContract.Calendars._ID)
                val accountTypeIndex = cursor.getColumnIndex(CalendarContract.Calendars.ACCOUNT_TYPE)
                while (cursor.moveToNext()) {
                    val accountType = cursor.getString(accountTypeIndex).orEmpty()
                    if (accountType !in setOf("LOCAL", "com.android.calendar")) add(cursor.getLong(idIndex))
                }
            }
        }.orEmpty()
    }
}


