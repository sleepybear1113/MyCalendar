package cn.sleepystar.mycalendar.system

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.Manifest
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import androidx.core.content.ContextCompat
import cn.sleepystar.mycalendar.data.model.*
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

data class SystemCalendarChoice(val id: Long, val name: String, val account: String, val writable: Boolean, val accountType: String = "LOCAL")

class SystemCalendarDataSource(private val context: Context) {
    internal val resolver get() = context.contentResolver
    fun hasReadPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    fun hasWritePermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun calendars(): Result<List<SystemCalendarChoice>> = runCatching {
        check(hasReadPermission()) { "请先授予读取系统日历权限" }
        resolver.query(CalendarContract.Calendars.CONTENT_URI, arrayOf("_id", "calendar_displayName", "account_name", "calendar_access_level", "account_type"),
            "visible=1", null, "isPrimary DESC, _id ASC")?.use { cursor ->
            buildList { while (cursor.moveToNext()) add(SystemCalendarChoice(cursor.getLong(0), cursor.getString(1).orEmpty(),
                cursor.getString(2).orEmpty(), cursor.getInt(3) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR, cursor.getString(4).orEmpty())) }
        } ?: error("系统日历未返回数据")
    }

    fun saveEvent(event: CalendarEvent, selectedCalendarId: Long? = event.systemCalendarId): Result<Long> = runCatching {
        check(hasReadPermission() && hasWritePermission()) { "系统日历读写权限未授予" }
        val calendarId = event.systemCalendarId ?: selectedCalendarId ?: error("请在设置中选择要写入的日历")
        check(calendars().getOrThrow().any { it.id == calendarId && it.writable }) { "目标日历已不存在或没有写入权限" }
        val values = event.providerValues().apply { put(Events.CALENDAR_ID, calendarId) }
        val operations = arrayListOf<ContentProviderOperation>()
        if (event.systemEventId == null) {
            operations += ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(values).build()
        } else {
            operations += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Events.CONTENT_URI, event.systemEventId))
                .withValues(values).withExpectedCount(1).build()
        }
        appendReminderOperations(operations, event)
        event.systemEventId?.takeIf { isUnsynced(it) }?.let { appendExceptionRefresh(operations, it) }
        val results = resolver.applyBatch(CalendarContract.AUTHORITY, operations)
        event.systemEventId ?: ContentUris.parseId(results.first().uri ?: error("系统日历没有返回事件标识"))
    }

    internal fun appendReminderOperations(operations: ArrayList<ContentProviderOperation>, event: CalendarEvent) {
        event.systemEventId?.let { id ->
            operations += ContentProviderOperation.newDelete(CalendarContract.Reminders.CONTENT_URI)
                .withSelection("event_id=? AND method=?", arrayOf(id.toString(), CalendarContract.Reminders.METHOD_ALERT.toString())).build()
        }
        if (event.remindSystemCalendar && event.reminderMinute != null) {
            val minutes = if (event.allDay) event.reminderMinute - event.allDayReminderTime.toSecondOfDay() / 60 else event.reminderMinute
            require(minutes >= 0) { "系统日历不支持此全天提醒时刻，请使用应用提醒或提前到前一天" }
            val op = ContentProviderOperation.newInsert(CalendarContract.Reminders.CONTENT_URI)
                .withValue(CalendarContract.Reminders.MINUTES, minutes).withValue(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
            if (event.systemEventId != null) op.withValue(CalendarContract.Reminders.EVENT_ID, event.systemEventId)
            else op.withValueBackReference(CalendarContract.Reminders.EVENT_ID, 0)
            operations += op.build()
        }
    }

    fun deleteEvent(systemEventId: Long): Result<Unit> = runCatching {
        check(hasWritePermission()) { "没有系统日历写入权限" }
        resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, systemEventId), null, null)
        Unit
    }

    fun deleteEvents(ids: List<Long>): Result<Unit> = runCatching {
        check(hasWritePermission()) { "没有系统日历写入权限" }
        resolver.applyBatch(CalendarContract.AUTHORITY, ArrayList(ids.distinct().map {
            ContentProviderOperation.newDelete(ContentUris.withAppendedId(Events.CONTENT_URI, it)).build()
        }))
        Unit
    }

    fun loadEvents(start: LocalDate, end: LocalDate): Result<List<CalendarEvent>> = runCatching {
        check(hasReadPermission()) { "没有系统日历读取权限，已保留上次缓存" }
        queryInstances(start, end)
    }

    internal fun CalendarEvent.providerValues(): ContentValues = ContentValues().apply {
        put(Events.TITLE, title); put(Events.DESCRIPTION, description); put(Events.EVENT_LOCATION, location)
        val firstDate = if (repeatRule != EventRepeatRule.NONE)
            cn.sleepystar.mycalendar.util.occurrenceDates(copy(excludedDates = emptySet()), start.toLocalDate(), start.toLocalDate().plusYears(8)).firstOrNull()
                ?: error("重复范围中没有有效日期，请调整开始日期或重复截止日期") else start.toLocalDate()
        val exportedStart = cn.sleepystar.mycalendar.util.occurrenceStart(this@providerValues, firstDate)
        put(Events.DTSTART, providerMillis(exportedStart, allDay))
        put(Events.ALL_DAY, if (allDay) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (allDay) "UTC" else java.time.ZoneId.systemDefault().id)
        put(Events.EVENT_COLOR, colorArgb)
        val rule = providerRule()
        val rdates = providerRDates()
        put(Events.RRULE, rule); put(Events.RDATE, rdates)
        if (rule != null || rdates != null) {
            putNull(Events.DTEND)
            put(Events.DURATION, if (allDay) "P${Duration.between(start, end).toDays().coerceAtLeast(1)}D" else "PT${Duration.between(start, end).seconds}S")
        } else { put(Events.DTEND, providerMillis(end, allDay)); putNull(Events.DURATION) }
        put(Events.EXDATE, excludedDates.takeIf { it.isNotEmpty() }?.sorted()?.joinToString(",") {
            providerDate(if (allDay) it.atStartOfDay() else it.atTime(start.toLocalTime()), allDay)
        })
        put(Events.HAS_ALARM, if (remindSystemCalendar && reminderMinute != null) 1 else 0)
    }
}
