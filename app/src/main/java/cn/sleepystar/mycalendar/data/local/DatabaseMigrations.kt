package cn.sleepystar.mycalendar.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE widget_configs ADD COLUMN fontScale REAL NOT NULL DEFAULT 1.0")
        database.execSQL("ALTER TABLE widget_configs ADD COLUMN dateFontScale REAL NOT NULL DEFAULT 1.0")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE holiday_info ADD COLUMN traditionalFestivalText TEXT")
        database.execSQL("ALTER TABLE holiday_info ADD COLUMN gregorianFestivalText TEXT")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Existing events keep their previous behavior: gated by the global notification /
        // write-system-calendar switches, so BOTH preserves both channels.
        database.execSQL("ALTER TABLE events ADD COLUMN reminderType TEXT NOT NULL DEFAULT 'BOTH'")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Replace the single reminderType column with three independent channel switches.
        // A column set change requires recreating the table; old reminderType maps to the
        // new booleans (SYSTEM/BOTH -> 系统级提醒, APP/BOTH -> APP提醒; 系统闹钟 defaults off).
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `events_new` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `title` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `location` TEXT,
                `startIso` TEXT NOT NULL,
                `endIso` TEXT NOT NULL,
                `allDay` INTEGER NOT NULL,
                `colorArgb` INTEGER NOT NULL,
                `kind` TEXT NOT NULL,
                `repeatRule` TEXT NOT NULL,
                `sourceType` TEXT NOT NULL,
                `readOnly` INTEGER NOT NULL,
                `systemEventId` INTEGER,
                `remindSystemCalendar` INTEGER NOT NULL,
                `remindInApp` INTEGER NOT NULL,
                `remindSystemClock` INTEGER NOT NULL,
                `createdAtEpochMillis` INTEGER NOT NULL,
                `updatedAtEpochMillis` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        database.execSQL(
            """
            INSERT INTO `events_new` (
                `id`, `title`, `description`, `location`, `startIso`, `endIso`, `allDay`, `colorArgb`,
                `kind`, `repeatRule`, `sourceType`, `readOnly`, `systemEventId`,
                `remindSystemCalendar`, `remindInApp`, `remindSystemClock`,
                `createdAtEpochMillis`, `updatedAtEpochMillis`
            )
            SELECT
                `id`, `title`, `description`, `location`, `startIso`, `endIso`, `allDay`, `colorArgb`,
                `kind`, `repeatRule`, `sourceType`, `readOnly`, `systemEventId`,
                CASE WHEN `reminderType` IN ('SYSTEM','BOTH') THEN 1 ELSE 0 END,
                CASE WHEN `reminderType` IN ('APP','BOTH') THEN 1 ELSE 0 END,
                0,
                `createdAtEpochMillis`, `updatedAtEpochMillis`
            FROM `events`
            """.trimIndent()
        )
        database.execSQL("DROP TABLE `events`")
        database.execSQL("ALTER TABLE `events_new` RENAME TO `events`")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_events_startIso` ON `events` (`startIso`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_events_endIso` ON `events` (`endIso`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_events_sourceType` ON `events` (`sourceType`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_events_systemEventId` ON `events` (`systemEventId`)")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Collapse the multi-reminder child table into a single nullable column on events.
        // Each event carried at most one reminder in practice; keep the smallest minutesBefore
        // if several rows existed. NULL means "no reminder".
        database.execSQL("ALTER TABLE events ADD COLUMN reminderMinute INTEGER")
        database.execSQL(
            "UPDATE events SET reminderMinute = (" +
                "SELECT MIN(minutesBefore) FROM event_reminders WHERE event_reminders.eventId = events.id)"
        )
        database.execSQL("DROP TABLE event_reminders")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(database: SupportSQLiteDatabase) {
        listOf("repeatDay INTEGER", "repeatUntilIso TEXT", "allDayReminderTime TEXT NOT NULL DEFAULT '09:00'",
            "parentEventId INTEGER", "originalOccurrenceDateIso TEXT", "systemCalendarId INTEGER",
            "systemRRule TEXT", "systemRDate TEXT", "systemOriginalStartIso TEXT",
            "syncState TEXT NOT NULL DEFAULT 'LOCAL_ONLY'", "syncError TEXT", "syncThroughDateIso TEXT"
        ).forEach { database.execSQL("ALTER TABLE events ADD COLUMN $it") }
        // Previous versions stored an inclusive all-day end and sometimes retained timed hours.
        database.execSQL("UPDATE events SET startIso = substr(startIso, 1, 10) || 'T00:00', endIso = date(substr(endIso, 1, 10), '+1 day') || 'T00:00' WHERE allDay = 1")
        database.execSQL("UPDATE events SET syncState = 'SYNCED' WHERE systemEventId IS NOT NULL")
        database.execSQL("ALTER TABLE widget_configs ADD COLUMN displayedMonthIso TEXT")
        database.execSQL("CREATE TABLE IF NOT EXISTS holiday_sources (url TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, importedAt INTEGER NOT NULL, dayCount INTEGER NOT NULL, firstDate TEXT NOT NULL, lastDate TEXT NOT NULL)")
        database.execSQL("CREATE TABLE IF NOT EXISTS holiday_overrides (sourceUrl TEXT NOT NULL, dateIso TEXT NOT NULL, name TEXT NOT NULL, isOffDay INTEGER NOT NULL, importedAt INTEGER NOT NULL, PRIMARY KEY(sourceUrl, dateIso))")
    }
}
