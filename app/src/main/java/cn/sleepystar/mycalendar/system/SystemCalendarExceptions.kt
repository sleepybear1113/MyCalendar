package cn.sleepystar.mycalendar.system

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract.Events
import cn.sleepystar.mycalendar.data.model.CalendarEvent

internal fun SystemCalendarDataSource.isUnsynced(id: Long): Boolean = resolver.query(
    ContentUris.withAppendedId(Events.CONTENT_URI, id), arrayOf(Events._SYNC_ID), null, null, null,
)?.use { it.moveToFirst() && it.getString(0).isNullOrEmpty() } ?: false

/** AOSP cannot expand a master and its unsynced exceptions together incrementally.
 * After rebuilding the master, restore the independent exception time rows without
 * changing their ORIGINAL_ID linkage. Cancelled instances stay absent.
 */
internal fun SystemCalendarDataSource.appendExceptionRefresh(
    operations: ArrayList<ContentProviderOperation>, masterId: Long, skipId: Long? = null,
) {
    resolver.query(Events.CONTENT_URI,
        arrayOf(Events._ID, Events.DTSTART, Events.DTEND, Events.ALL_DAY, Events.EVENT_TIMEZONE),
        "${Events.ORIGINAL_ID}=? AND ${Events.DELETED}=0 AND (${Events.STATUS} IS NULL OR ${Events.STATUS}!=?)",
        arrayOf(masterId.toString(), Events.STATUS_CANCELED.toString()), null)?.use { cursor ->
        while (cursor.moveToNext()) {
            val id = cursor.getLong(0)
            if (id == skipId) continue
            operations += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Events.CONTENT_URI, id))
                .withValues(ContentValues().apply {
                    put(Events.DTSTART, cursor.getLong(1)); put(Events.DTEND, cursor.getLong(2))
                    put(Events.ALL_DAY, cursor.getInt(3)); put(Events.EVENT_TIMEZONE, cursor.getString(4))
                }).build()
        }
    }
}

internal fun exceptionTimes(event: CalendarEvent) = ContentValues().apply {
    put(Events.DTSTART, providerMillis(event.start, event.allDay))
    put(Events.DTEND, providerMillis(event.end, event.allDay))
    put(Events.ALL_DAY, if (event.allDay) 1 else 0)
    put(Events.EVENT_TIMEZONE, if (event.allDay) "UTC" else java.time.ZoneId.systemDefault().id)
}
