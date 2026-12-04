package cn.sleepystar.mycalendar

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cn.sleepystar.mycalendar.data.local.AppDatabase
import cn.sleepystar.mycalendar.data.local.MIGRATION_6_7
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    @Test fun version6MigratesWithoutLosingEventsAndNormalizesAllDayEnd() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "migration-review-test.db"
        context.deleteDatabase(name)
        val schema = JSONObject(instrumentation.context.assets.open("cn.sleepystar.mycalendar.data.local.AppDatabase/7.json").bufferedReader().use { it.readText() })
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        val raw = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null)
        try {
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                if (table in listOf("holiday_sources", "holiday_overrides")) continue
                var sql = entity.getString("createSql").replace("\u0024{TABLE_NAME}", table)
                if (table == "events") sql = sql.substringBefore(", `repeatDay`") + ")"
                if (table == "widget_configs") sql = sql.replace(", `displayedMonthIso` TEXT", "")
                raw.execSQL(sql)
                val indices = entity.optJSONArray("indices") ?: org.json.JSONArray()
                for (i in 0 until indices.length()) raw.execSQL(indices.getJSONObject(i).getString("createSql").replace("\u0024{TABLE_NAME}", table))
            }
            raw.execSQL("INSERT INTO events(id,title,description,startIso,endIso,allDay,colorArgb,kind,repeatRule,sourceType,readOnly,remindSystemCalendar,remindInApp,remindSystemClock,createdAtEpochMillis,updatedAtEpochMillis) VALUES(1,'旧全天事件','','2026-05-01T09:00','2026-05-03T10:00',1,0,'NORMAL','MONTHLY','LOCAL',0,0,1,0,1,1)")
            raw.execSQL("INSERT INTO event_excluded_dates(eventId,dateIso) VALUES(1,'2026-06-01')")
            raw.version = 6
        } finally { raw.close() }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(MIGRATION_6_7).build()
        try {
            val event = db.eventDao().getByIdOnce(1)!!
            assertEquals("旧全天事件", event.title)
            assertEquals("2026-05-01T00:00", event.startIso)
            assertEquals("2026-05-04T00:00", event.endIso)
            assertEquals("09:00", event.allDayReminderTime)
            assertEquals(listOf("2026-06-01"), db.eventDao().getExcludedDatesOnce(1).map { it.dateIso })
        } finally { db.close(); context.deleteDatabase(name) }
    }
}
