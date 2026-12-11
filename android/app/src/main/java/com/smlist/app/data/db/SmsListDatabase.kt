package com.smlist.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration

@Database(
    entities = [
        CategoryEntity::class,
        RecurringSeriesEntity::class,
        TaskEntity::class,
        TaskOccurrenceEntity::class,
        ReminderEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class SmsListDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun categoryDao(): CategoryDao
    abstract fun recurringSeriesDao(): RecurringSeriesDao
    abstract fun occurrenceDao(): OccurrenceDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        const val DB_NAME = "sms_list.db"

        val ALL_MIGRATIONS: Array<Migration> = emptyArray()

        @Volatile
        private var instance: SmsListDatabase? = null

        fun getInstance(context: Context): SmsListDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmsListDatabase::class.java,
                    DB_NAME,
                )
                    // Never call fallbackToDestructiveMigration(): fail visibly rather than silently erasing user tasks.
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { instance = it }
            }
    }
}
