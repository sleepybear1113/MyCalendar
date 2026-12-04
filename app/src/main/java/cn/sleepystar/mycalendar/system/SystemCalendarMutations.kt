package cn.sleepystar.mycalendar.system

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import cn.sleepystar.mycalendar.data.model.*
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Fetch the master, rather than accidentally using an expanded instance as the series DTSTART. */
fun SystemCalendarDataSource.loadSeriesForEdit(instance: CalendarEvent): CalendarEvent {
    val id = instance.parentEventId ?: requireNotNull(instance.systemEventId)
    return resolver.query(ContentUris.withAppendedId(Events.CONTENT_URI, id),
        arrayOf(Events.DTSTART, Events.DTEND, Events.DURATION, Events.RRULE, Events.RDATE, Events.EXDATE,
            Events.TITLE, Events.DESCRIPTION, Events.EVENT_LOCATION, Events.ALL_DAY, Events.EVENT_COLOR), null, null, null)?.use { c ->
        check(c.moveToFirst()) { "系统事件已被删除" }
        val allDay = c.getInt(9) == 1
        val zone = if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(c.getLong(0)).atZone(zone).toLocalDateTime()
        val end = if (!c.isNull(1)) Instant.ofEpochMilli(c.getLong(1)).atZone(zone).toLocalDateTime()
            else start.plus(parseProviderDuration(c.getString(2)))
        val excluded = c.getString(5).orEmpty().split(',').filter { it.isNotBlank() }.map {
            // EXDATE may carry an optional VALUE/TZID prefix; keep its date component.
            val value = it.substringAfterLast(':')
            if (value.endsWith("Z")) Instant.from(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmssX").parse(value)).atZone(zone).toLocalDate()
            else LocalDate.parse(value.take(8), DateTimeFormatter.BASIC_ISO_DATE)
        }.toSet()
        instance.copy(title = c.getString(6).orEmpty(), description = c.getString(7).orEmpty(), location = c.getString(8),
            allDay = allDay, colorArgb = c.getInt(10).takeIf { it != 0 } ?: instance.colorArgb,
            start = start, end = end, systemEventId = id, parentEventId = null, systemRRule = c.getString(3), systemRDate = c.getString(4), excludedDates = excluded)
    } ?: error("无法读取系统事件")
}

fun SystemCalendarDataSource.changeImported(
    original: CalendarEvent, edited: CalendarEvent?, scope: EventChangeScope,
): Result<Long?> = runCatching {
    check(hasReadPermission() && hasWritePermission() && !original.readOnly) { "没有此系统日历的写入权限" }
    val providerId = original.parentEventId ?: requireNotNull(original.systemEventId)
    if (!original.isRepeating || scope == EventChangeScope.ALL) {
        if (edited == null) { deleteEvent(providerId).getOrThrow(); return@runCatching null }
        return@runCatching saveEvent(edited.copy(systemEventId = providerId, parentEventId = null)).getOrThrow()
    }
    val boundary = original.systemOriginalStart ?: original.start
    val master = loadSeriesForEdit(original)
    val unsynced = isUnsynced(providerId)
    if (scope == EventChangeScope.THIS_AND_FOLLOWING && boundary <= master.start) {
        if (edited == null) { deleteEvent(providerId).getOrThrow(); return@runCatching null }
        return@runCatching saveEvent(edited.copy(systemEventId = providerId, parentEventId = null)).getOrThrow()
    }
    val operations = arrayListOf<ContentProviderOperation>()
    if (scope == EventChangeScope.THIS_OCCURRENCE) {
        val exception = (edited ?: original).copy(systemEventId = if (original.parentEventId == null) null else original.systemEventId, repeatRule = EventRepeatRule.NONE,
            systemRRule = null, systemRDate = null, excludedDates = emptySet())
        val values = with(this) { exception.providerValues() }.apply {
            put(Events.CALENDAR_ID, original.systemCalendarId)
            put(Events.ORIGINAL_ID, providerId)
            put(Events.ORIGINAL_INSTANCE_TIME, providerMillis(boundary, original.allDay))
            put(Events.ORIGINAL_ALL_DAY, if (original.allDay) 1 else 0)
            put(Events.STATUS, if (edited == null) Events.STATUS_CANCELED else Events.STATUS_CONFIRMED)
        }
        operations += if (exception.systemEventId == null) ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(values).build()
            else ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Events.CONTENT_URI, exception.systemEventId)).withValues(values).withExpectedCount(1).build()
        if (edited != null) appendReminderOperations(operations, exception)
        // AOSP's incremental expansion uses the exception ID for an unsynced series.
        // Refresh the master in this same transaction so all unchanged instances survive.
        operations += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Events.CONTENT_URI, providerId))
            .withValues(recurrenceValues(if (unsynced) master.copy(excludedDates = master.excludedDates + boundary.toLocalDate()) else master)).withExpectedCount(1).build()
        if (unsynced) {
            appendExceptionRefresh(operations, providerId, exception.systemEventId)
            if (edited != null) {
                val refresh = ContentProviderOperation.newUpdate(Events.CONTENT_URI)
                    .withSelection("${Events._ID}=?", arrayOf((exception.systemEventId ?: 0).toString()))
                    .withValues(exceptionTimes(exception))
                if (exception.systemEventId == null) refresh.withSelectionBackReference(0, 0)
                operations += refresh.build()
            }
        }
    } else {
        val rawRule = master.systemRRule
        // Preserve a finite series' original end without counting only visible (non-excluded)
        // instances. LAST_DATE is computed by the provider from the complete recurrence.
        val count = rawRule?.split(';')?.firstOrNull { it.startsWith("COUNT=") }?.substringAfter('=')?.toIntOrNull()
        val followingRule = if (count != null && edited != null) {
            val lastEnd = resolver.query(ContentUris.withAppendedId(Events.CONTENT_URI, providerId), arrayOf(Events.LAST_DATE), null, null, null)?.use {
                check(it.moveToFirst() && !it.isNull(0)) { "系统日历未提供有限重复的截止时间" }; it.getLong(0)
            } ?: error("无法读取重复截止时间")
            val lastStart = Instant.ofEpochMilli(lastEnd - Duration.between(master.start, master.end).toMillis())
                .atZone(if (master.allDay) ZoneOffset.UTC else ZoneId.systemDefault()).toLocalDateTime()
            // Moving the time of this-and-following also moves the final occurrence's time.
            val shiftedLast = lastStart.plus(Duration.between(boundary, edited.start))
            rawRule.split(';').filterNot { it.startsWith("COUNT=") || it.startsWith("UNTIL=") }
                .plus("UNTIL=${providerDate(shiftedLast, master.allDay)}").joinToString(";")
        } else rawRule
        val splitDate = providerDate(boundary, original.allDay)
        val rdates = master.systemRDate.orEmpty().split(',').filter { it.isNotBlank() }
        val previous = recurrenceValues(master).apply {
            put(Events.RRULE, rawRule?.let { truncateRule(it, boundary, original.allDay) })
            put(Events.RDATE, rdates.filter { it < splitDate }.joinToString(",").ifBlank { null })
        }
        var followingValues: ContentValues? = null
        // Inserting first allows reminder back-references to use operation 0.
        if (edited != null) {
            val exceptionDates = resolver.query(Events.CONTENT_URI, arrayOf(Events.ORIGINAL_INSTANCE_TIME),
                "${Events.ORIGINAL_ID}=? AND ${Events.DELETED}=0", arrayOf(providerId.toString()), null)?.use { cursor ->
                buildSet {
                    while (cursor.moveToNext()) add(Instant.ofEpochMilli(cursor.getLong(0))
                        .atZone(if (master.allDay) ZoneOffset.UTC else ZoneId.systemDefault()).toLocalDate())
                }
            }.orEmpty()
            val following = edited.copy(systemEventId = null, parentEventId = null,
                systemRRule = if (edited.systemRRule != null) followingRule else null,
                systemRDate = if (edited.systemRDate != null) rdates.filter { it >= splitDate }.joinToString(",").ifBlank { null } else null,
                excludedDates = (master.excludedDates + exceptionDates).filter {
                    it >= boundary.toLocalDate() && !(original.parentEventId != null && it == boundary.toLocalDate())
                }.toSet())
            followingValues = with(this) { following.providerValues() }.apply { put(Events.CALENDAR_ID, original.systemCalendarId) }
            operations += ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(followingValues).build()
            appendReminderOperations(operations, following)
        }
        operations += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Events.CONTENT_URI, providerId))
            .withValues(previous).withExpectedCount(1).build()
        // Keep existing modified/cancelled instances attached to the correct half.
        val selection = "${Events.ORIGINAL_ID}=? AND ${Events.ORIGINAL_INSTANCE_TIME}>=?"
        val args = arrayOf(providerId.toString(), providerMillis(boundary, original.allDay).toString())
        operations += if (edited == null) ContentProviderOperation.newDelete(Events.CONTENT_URI).withSelection(selection, args).build()
            else ContentProviderOperation.newUpdate(Events.CONTENT_URI).withSelection(selection, args)
                .withValueBackReference(Events.ORIGINAL_ID, 0).withValue(Events.ORIGINAL_SYNC_ID, null).build()
        if (edited != null && original.parentEventId != null) operations += ContentProviderOperation.newDelete(
            ContentUris.withAppendedId(Events.CONTENT_URI, requireNotNull(original.systemEventId))).build()
        operations += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Events.CONTENT_URI, providerId))
            .withValues(previous).withExpectedCount(1).build()
        if (edited != null) operations += ContentProviderOperation.newUpdate(Events.CONTENT_URI)
            .withSelection("${Events._ID}=?", arrayOf("0")).withSelectionBackReference(0, 0)
            .withValues(requireNotNull(followingValues)).withExpectedCount(1).build()
        appendExceptionRefresh(operations, providerId, if (original.parentEventId != null) original.systemEventId else null)
    }
    val results = resolver.applyBatch(CalendarContract.AUTHORITY, operations)
    if (edited == null) null else results.first().uri?.let(ContentUris::parseId) ?: original.systemEventId
}

private fun parseProviderDuration(value: String): Duration =
    if (value.matches(Regex("P\\d+S"))) Duration.ofSeconds(value.drop(1).dropLast(1).toLong()) else Duration.parse(value)

private fun SystemCalendarDataSource.recurrenceValues(event: CalendarEvent): ContentValues = with(this) {
    event.providerValues().apply {
        keySet().toList().filterNot { it in setOf(Events.DTSTART, Events.DTEND, Events.DURATION, Events.ALL_DAY,
            Events.EVENT_TIMEZONE, Events.RRULE, Events.RDATE, Events.EXDATE) }.forEach(::remove)
    }
}
