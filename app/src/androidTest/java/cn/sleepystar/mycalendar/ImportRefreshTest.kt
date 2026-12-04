package cn.sleepystar.mycalendar

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import cn.sleepystar.mycalendar.data.local.AppDatabase
import cn.sleepystar.mycalendar.data.model.EventSourceType
import cn.sleepystar.mycalendar.data.repository.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

class ImportRefreshTest {
    @Test fun identicalImportDoesNotWriteAndDeltaKeepsLocalAndOutsideRangeEvents() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.eventDao()
            val imported = sampleEvent().copy(id = -1, sourceType = EventSourceType.SYSTEM_IMPORTED).toEntity()
            val local = sampleEvent().copy(id = 1).toEntity()
            val boundary = imported.copy(id = -2, startIso = "2025-12-31T23:00", endIso = "2026-01-01T00:00")
            dao.insertEvent(local)
            dao.insertEvent(boundary)
            val start = "2026-01-01T00:00"
            val end = "2026-02-01T00:00"
            assertTrue(dao.replaceSystemEventsInRange(start, end, listOf(imported)))
            // Audit actual SQL mutations, not just the method's reported result.
            withContext(Dispatchers.IO) {
                db.openHelper.writableDatabase.apply {
                    execSQL("CREATE TABLE write_audit (operation TEXT)")
                    listOf("INSERT", "UPDATE", "DELETE").forEach { operation ->
                        execSQL("CREATE TRIGGER audit_$operation AFTER $operation ON events BEGIN INSERT INTO write_audit VALUES ('$operation'); END")
                    }
                }
            }
            repeat(20) { assertFalse(dao.replaceSystemEventsInRange(start, end, listOf(imported.copy())) ) }
            withContext(Dispatchers.IO) {
                db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM write_audit").use {
                    assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0))
                }
            }
            val changed = imported.copy(title = "Changed")
            assertTrue(dao.replaceSystemEventsInRange(start, end, listOf(changed)))
            assertEquals(changed, dao.getByIdOnce(-1))
            assertEquals(local, dao.getByIdOnce(1))
            assertEquals(boundary, dao.getByIdOnce(-2))
            assertTrue(dao.replaceSystemEventsInRange(start, end, emptyList()))
            assertNull(dao.getByIdOnce(-1))
            assertEquals(setOf(1L, -2L), dao.getAllOnce().map { it.id }.toSet())
        } finally { db.close() }
    }
}
