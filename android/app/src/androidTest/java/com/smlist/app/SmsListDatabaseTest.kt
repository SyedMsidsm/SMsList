package com.smlist.app

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.RepeatRuleType
import com.smlist.app.domain.BackupParseResult
import com.smlist.app.domain.TaskJsonBackup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmsListDatabaseTest {

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SmsListDatabase::class.java,
    )

    @Test
    fun schemaV1OpensAndPreservesDataAcrossReopen() {
        val dbName = "migration-test-v1"
        migrationHelper.createDatabase(dbName, 1).apply {
            execSQL(
                """
                INSERT INTO tasks (
                    id, title, notes, categoryId, importance, estimatedMinutes,
                    startLocalDateTime, deadlineLocalDate, deadlineLocalTime,
                    seriesId, isPinned, createdAtEpochMs, updatedAtEpochMs,
                    completedAtEpochMs, deletedAtEpochMs
                ) VALUES (
                    'task-stable-1', 'Buy milk', '', NULL, 'HIGH', NULL,
                    NULL, NULL, NULL, NULL, 0, 1000, 1000, NULL, NULL
                )
                """.trimIndent(),
            )
            close()
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val reopened = Room.databaseBuilder(context, SmsListDatabase::class.java, dbName)
            .addMigrations(*SmsListDatabase.ALL_MIGRATIONS)
            .build()
        try {
            runBlocking {
                val loaded = reopened.taskDao().getById("task-stable-1")
                assertNotNull(loaded)
                assertEquals("Buy milk", loaded!!.title)
                assertEquals(Importance.HIGH, loaded.importance)
            }
        } finally {
            reopened.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun deletingCategoryMovesTasksToUncategorizedAndTaskDeleteCascades() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SmsListDatabase::class.java).build()
        try {
            val now = 2000L
            val category = CategoryEntity(id = "cat-1", name = "Study", createdAtEpochMs = now, updatedAtEpochMs = now)
            db.categoryDao().insert(category)

            val task = TaskEntity(
                id = "task-1",
                title = "Read chapter 4",
                categoryId = category.id,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            db.taskDao().insert(task)

            val occurrence = TaskOccurrenceEntity(
                id = "occ-1",
                taskId = task.id,
                occurrenceDateIso = "2026-12-06",
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            db.occurrenceDao().insert(occurrence)

            val reminder = ReminderEntity(
                id = "rem-1",
                occurrenceId = occurrence.id,
                anchorType = ReminderAnchorType.CUSTOM,
                triggerAtEpochMs = now + 60_000L,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            db.reminderDao().insert(reminder)

            // Deleting category must keep the task as Uncategorized (categoryId == null).
            db.categoryDao().deleteById(category.id)
            val afterCategoryDelete = db.taskDao().getById(task.id)
            assertNotNull(afterCategoryDelete)
            assertNull(afterCategoryDelete!!.categoryId)

            // Hard-deleting task must cascade to its occurrences and reminders.
            db.taskDao().hardDelete(task.id)
            assertNull(db.occurrenceDao().getById(occurrence.id))
            assertNull(db.reminderDao().getById(reminder.id))
            assertEquals(0, db.taskDao().observeActiveTasks().first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun recurringSeriesRejectsDuplicateOccurrenceForSameDate() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SmsListDatabase::class.java).build()
        try {
            val now = 3000L
            val series = RecurringSeriesEntity(
                id = "ser-1",
                ruleType = RepeatRuleType.DAILY,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            db.recurringSeriesDao().insert(series)

            val task = TaskEntity(
                id = "task-rec-1",
                title = "Daily walk",
                seriesId = series.id,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            db.taskDao().insert(task)

            db.occurrenceDao().insert(
                TaskOccurrenceEntity(
                    id = "occ-a",
                    taskId = task.id,
                    seriesId = series.id,
                    occurrenceDateIso = "2026-12-06",
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                ),
            )

            try {
                db.occurrenceDao().insert(
                    TaskOccurrenceEntity(
                        id = "occ-b",
                        taskId = task.id,
                        seriesId = series.id,
                        occurrenceDateIso = "2026-12-06",
                        createdAtEpochMs = now,
                        updatedAtEpochMs = now,
                    ),
                )
                fail("Expected SQLiteConstraintException for duplicate (seriesId, occurrenceDateIso)")
            } catch (_: SQLiteConstraintException) {
                // Expected: unique index prevents duplicate recurring occurrences on clock/timezone shifts.
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun exportAndImportRestoresFullDatabaseAfterWipe() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceDb = Room.inMemoryDatabaseBuilder(context, SmsListDatabase::class.java).build()
        val restoredDb = Room.inMemoryDatabaseBuilder(context, SmsListDatabase::class.java).build()
        try {
            val now = 4000L
            val cat = CategoryEntity("cat-exp", "Personal", now, now)
            val series = RecurringSeriesEntity(
                id = "ser-exp",
                ruleType = RepeatRuleType.DAILY,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            val task = TaskEntity(
                id = "task-exp",
                title = "Exported task",
                notes = "Keep safe",
                categoryId = cat.id,
                importance = Importance.HIGH,
                estimatedMinutes = 20,
                deadlineLocalDate = "2026-12-20",
                deadlineLocalTime = "18:00",
                seriesId = series.id,
                isPinned = true,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            val occ = TaskOccurrenceEntity(
                id = "occ-exp",
                taskId = task.id,
                seriesId = series.id,
                occurrenceDateIso = "2026-12-20",
                deadlineLocalDate = "2026-12-20",
                deadlineLocalTime = "18:00",
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            val rem = ReminderEntity(
                id = "rem-exp",
                occurrenceId = occ.id,
                anchorType = ReminderAnchorType.DEADLINE,
                offsetMinutes = -15,
                triggerAtEpochMs = now + 120_000L,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )

            sourceDb.categoryDao().insert(cat)
            sourceDb.recurringSeriesDao().insert(series)
            sourceDb.taskDao().insert(task)
            sourceDb.occurrenceDao().insert(occ)
            sourceDb.reminderDao().insert(rem)

            val json = TaskJsonBackup.exportFromDatabase(sourceDb)
            val parsed = TaskJsonBackup.parseFromJson(json) as BackupParseResult.Success

            // Pre-populate a category with the same name under a different ID to verify collision remapping.
            restoredDb.categoryDao().insert(CategoryEntity("cat-existing", "Personal", now, now))

            val summary = TaskJsonBackup.importIntoDatabase(restoredDb, parsed.payload)
            assertEquals(1, summary.tasksCount)
            assertEquals(1, summary.remindersCount)

            val loadedTask = restoredDb.taskDao().getById("task-exp")
            assertNotNull(loadedTask)
            assertEquals("Exported task", loadedTask!!.title)
            assertEquals("cat-existing", loadedTask.categoryId)
            assertEquals(true, loadedTask.isPinned)
            assertNotNull(restoredDb.recurringSeriesDao().getById("ser-exp"))
            assertNotNull(restoredDb.occurrenceDao().getById("occ-exp"))
            assertNotNull(restoredDb.reminderDao().getById("rem-exp"))
        } finally {
            sourceDb.close()
            restoredDb.close()
        }
    }
}
