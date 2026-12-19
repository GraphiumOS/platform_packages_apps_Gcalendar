package com.graphium.calendar.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.graphium.calendar.model.AccessLevel
import com.graphium.calendar.model.AccountType
import com.graphium.calendar.model.EventCategory
import com.graphium.calendar.model.EventPriority
import java.time.ZoneId

class CalendarDbHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_CALENDARS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                color_int INTEGER NOT NULL,
                is_visible INTEGER NOT NULL DEFAULT 1,
                is_private INTEGER NOT NULL DEFAULT 0,
                account_type TEXT NOT NULL DEFAULT 'LOCAL',
                is_encrypted INTEGER NOT NULL DEFAULT 1,
                access_level TEXT NOT NULL DEFAULT 'OWNER',
                sync_url TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_EVENTS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                uid TEXT NOT NULL,
                calendar_id INTEGER NOT NULL,
                title TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                location TEXT NOT NULL DEFAULT '',
                meeting_link TEXT NOT NULL DEFAULT '',
                start_millis INTEGER NOT NULL,
                end_millis INTEGER NOT NULL,
                is_all_day INTEGER NOT NULL DEFAULT 0,
                time_zone_id TEXT NOT NULL,
                recurrence_rule TEXT NOT NULL DEFAULT 'NONE',
                recurrence_count INTEGER NOT NULL DEFAULT 0,
                recurrence_until INTEGER NOT NULL DEFAULT 0,
                category TEXT NOT NULL DEFAULT 'PERSONAL',
                priority TEXT NOT NULL DEFAULT 'NORMAL',
                is_private INTEGER NOT NULL DEFAULT 0,
                reminders_json TEXT NOT NULL DEFAULT '[15]',
                location_reminder TEXT NOT NULL DEFAULT '',
                persistent_alert INTEGER NOT NULL DEFAULT 0,
                reminder_sound_uri TEXT NOT NULL DEFAULT '',
                prep_minutes INTEGER NOT NULL DEFAULT 0,
                travel_minutes INTEGER NOT NULL DEFAULT 0,
                notes TEXT NOT NULL DEFAULT '',
                attachments_json TEXT NOT NULL DEFAULT '[]',
                attendees_json TEXT NOT NULL DEFAULT '[]',
                color_override INTEGER,
                is_completed INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_events_start ON $TABLE_EVENTS(start_millis)")
        db.execSQL("CREATE INDEX idx_events_calendar ON $TABLE_EVENTS(calendar_id)")

        db.execSQL(
            """
            CREATE TABLE $TABLE_TASKS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                notes TEXT NOT NULL DEFAULT '',
                due_date_millis INTEGER,
                priority TEXT NOT NULL DEFAULT 'NORMAL',
                is_completed INTEGER NOT NULL DEFAULT 0,
                follow_up_minutes INTEGER NOT NULL DEFAULT 60,
                calendar_id INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_HABITS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                target_days_per_week INTEGER NOT NULL DEFAULT 5,
                color_int INTEGER NOT NULL,
                completed_dates_json TEXT NOT NULL DEFAULT '[]',
                reminder_time TEXT NOT NULL DEFAULT '08:00'
            )
            """.trimIndent()
        )

        seedFreshCalendarsAndPublicHolidays(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_EVENTS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_CALENDARS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_TASKS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_HABITS")
        onCreate(db)
    }

    /**
     * Starts fresh with zero pre-filled personal events, tasks, or habits.
     * Creates a clean Personal calendar plus a built-in Public Holidays & Festivals calendar.
     */
    private fun seedFreshCalendarsAndPublicHolidays(db: SQLiteDatabase) {
        insertCalendar(
            db = db,
            name = "Personal",
            colorInt = 0xFF2B5CE6.toInt(),
            type = AccountType.LOCAL,
            isPrivate = false,
            access = AccessLevel.OWNER
        )

        val holidaysCalId = insertCalendar(
            db = db,
            name = "Public Holidays & Festivals",
            colorInt = 0xFFD84315.toInt(),
            type = AccountType.PUBLIC,
            isPrivate = false,
            access = AccessLevel.VIEW_ONLY
        )

        val zone = ZoneId.systemDefault()
        for (holiday in PublicHolidaysCatalog.getAllHolidays()) {
            val startMillis = holiday.date.atStartOfDay(zone).toInstant().toEpochMilli()
            val endMillis = holiday.date.atTime(23, 59).atZone(zone).toInstant().toEpochMilli()
            val values = ContentValues().apply {
                put("uid", "public-holiday-${holiday.date}-${holiday.title.lowercase().replace(Regex("[^a-z0-9]+"), "-")}")
                put("calendar_id", holidaysCalId)
                put("title", holiday.title)
                put("description", holiday.description)
                put("location", "Public Holiday")
                put("meeting_link", "")
                put("start_millis", startMillis)
                put("end_millis", endMillis)
                put("is_all_day", 1)
                put("time_zone_id", zone.id)
                put("recurrence_rule", holiday.recurrence.name)
                put("recurrence_count", 0)
                put("recurrence_until", 0L)
                put("category", EventCategory.HOLIDAY.name)
                put("priority", EventPriority.NORMAL.name)
                put("is_private", 0)
                put("reminders_json", "[]")
                put("location_reminder", "")
                put("persistent_alert", 0)
                put("reminder_sound_uri", "")
                put("prep_minutes", 0)
                put("travel_minutes", 0)
                put("notes", holiday.description)
                put("attachments_json", "[]")
                put("attendees_json", "[]")
                put("is_completed", 0)
            }
            db.insert(TABLE_EVENTS, null, values)
        }
    }

    private fun insertCalendar(
        db: SQLiteDatabase,
        name: String,
        colorInt: Int,
        type: AccountType,
        isPrivate: Boolean,
        access: AccessLevel = AccessLevel.OWNER
    ): Long {
        val values = ContentValues().apply {
            put("name", name)
            put("color_int", colorInt)
            put("is_visible", 1)
            put("is_private", if (isPrivate) 1 else 0)
            put("account_type", type.name)
            put("is_encrypted", 0)
            put("access_level", access.name)
            put("sync_url", "")
        }
        return db.insert(TABLE_CALENDARS, null, values)
    }

    companion object {
        private const val DB_NAME = "graphium_calendar.db"
        private const val DB_VERSION = 3

        const val TABLE_CALENDARS = "calendars"
        const val TABLE_EVENTS = "events"
        const val TABLE_TASKS = "tasks"
        const val TABLE_HABITS = "habits"
    }
}
