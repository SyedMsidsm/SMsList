package com.smlist.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE deletedAtEpochMs IS NULL ORDER BY createdAtEpochMs DESC")
    fun observeActiveTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE deletedAtEpochMs IS NULL ORDER BY createdAtEpochMs DESC")
    suspend fun getAllActiveTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: String): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(task: TaskEntity)

    @Upsert
    suspend fun upsertAll(tasks: List<TaskEntity>)

    @Update
    suspend fun update(task: TaskEntity)

    @Query("UPDATE tasks SET isPinned = 0 WHERE isPinned = 1")
    suspend fun clearAllPins()

    @Query("UPDATE tasks SET isPinned = :pinned, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, updatedAtEpochMs: Long)

    @Transaction
    suspend fun pinExclusively(taskId: String, nowEpochMs: Long) {
        clearAllPins()
        setPinned(id = taskId, pinned = true, updatedAtEpochMs = nowEpochMs)
    }

    @Query(
        "UPDATE tasks SET completedAtEpochMs = :completedAtEpochMs, isPinned = 0, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :id",
    )
    suspend fun markCompleted(id: String, completedAtEpochMs: Long?, updatedAtEpochMs: Long)

    @Query(
        "UPDATE tasks SET completedAtEpochMs = :completedAtEpochMs, isPinned = :isPinned, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :id",
    )
    suspend fun restoreCompletionState(
        id: String,
        completedAtEpochMs: Long?,
        isPinned: Boolean,
        updatedAtEpochMs: Long,
    )

    @Query("UPDATE tasks SET deletedAtEpochMs = :deletedAtEpochMs, isPinned = 0, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :id")
    suspend fun markDeleted(id: String, deletedAtEpochMs: Long?, updatedAtEpochMs: Long)

    @Query("SELECT * FROM tasks WHERE deletedAtEpochMs IS NOT NULL")
    suspend fun getPendingDeleted(): List<TaskEntity>

    @Query("DELETE FROM tasks WHERE deletedAtEpochMs IS NOT NULL")
    suspend fun purgePendingDeleted()

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun hardDelete(id: String)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity)

    @Upsert
    suspend fun upsertAll(categories: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface RecurringSeriesDao {
    @Query("SELECT * FROM recurring_series")
    fun observeAll(): Flow<List<RecurringSeriesEntity>>

    @Query("SELECT * FROM recurring_series")
    suspend fun getAll(): List<RecurringSeriesEntity>

    @Query("SELECT * FROM recurring_series WHERE id = :id")
    suspend fun getById(id: String): RecurringSeriesEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(series: RecurringSeriesEntity)

    @Upsert
    suspend fun upsertAll(series: List<RecurringSeriesEntity>)

    @Update
    suspend fun update(series: RecurringSeriesEntity)

    @Query("DELETE FROM recurring_series WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM recurring_series WHERE id NOT IN (SELECT DISTINCT seriesId FROM tasks WHERE seriesId IS NOT NULL)")
    suspend fun deleteOrphanedSeries()
}

@Dao
interface OccurrenceDao {
    @Query("SELECT * FROM task_occurrences WHERE deletedAtEpochMs IS NULL ORDER BY occurrenceDateIso ASC")
    fun observeAllActive(): Flow<List<TaskOccurrenceEntity>>

    @Query("SELECT * FROM task_occurrences WHERE deletedAtEpochMs IS NULL ORDER BY occurrenceDateIso ASC")
    suspend fun getAllActive(): List<TaskOccurrenceEntity>

    @Query("SELECT * FROM task_occurrences WHERE taskId = :taskId AND deletedAtEpochMs IS NULL ORDER BY occurrenceDateIso ASC")
    fun observeForTask(taskId: String): Flow<List<TaskOccurrenceEntity>>

    @Query("SELECT * FROM task_occurrences WHERE taskId = :taskId ORDER BY occurrenceDateIso ASC")
    suspend fun getForTask(taskId: String): List<TaskOccurrenceEntity>

    @Query("SELECT * FROM task_occurrences WHERE seriesId = :seriesId ORDER BY occurrenceDateIso ASC")
    suspend fun getAllForSeries(seriesId: String): List<TaskOccurrenceEntity>

    @Query("SELECT * FROM task_occurrences WHERE taskId = :taskId AND seriesId IS NULL AND deletedAtEpochMs IS NULL LIMIT 1")
    suspend fun getPrimarySingleOccurrence(taskId: String): TaskOccurrenceEntity?

    @Query("SELECT * FROM task_occurrences WHERE id = :id")
    suspend fun getById(id: String): TaskOccurrenceEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(occurrence: TaskOccurrenceEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(occurrences: List<TaskOccurrenceEntity>)

    @Upsert
    suspend fun upsertAll(occurrences: List<TaskOccurrenceEntity>)

    @Update
    suspend fun update(occurrence: TaskOccurrenceEntity)

    @Query(
        "UPDATE task_occurrences SET completedAtEpochMs = :completedAtEpochMs, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :id",
    )
    suspend fun markCompleted(id: String, completedAtEpochMs: Long?, updatedAtEpochMs: Long)

    @Query(
        "UPDATE task_occurrences SET deletedAtEpochMs = :deletedAtEpochMs, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :id",
    )
    suspend fun markDeleted(id: String, deletedAtEpochMs: Long?, updatedAtEpochMs: Long)

    @Query("DELETE FROM task_occurrences WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query(
        "DELETE FROM task_occurrences WHERE seriesId = :seriesId AND completedAtEpochMs IS NULL AND occurrenceDateIso > :afterDateIso",
    )
    suspend fun deleteFutureUnfinishedForSeries(seriesId: String, afterDateIso: String)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY triggerAtEpochMs ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY triggerAtEpochMs ASC")
    suspend fun getAll(): List<ReminderEntity>

    @Upsert
    suspend fun upsertAll(reminders: List<ReminderEntity>)

    @Query("SELECT * FROM reminders WHERE occurrenceId = :occurrenceId ORDER BY triggerAtEpochMs ASC")
    fun observeForOccurrence(occurrenceId: String): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE occurrenceId = :occurrenceId ORDER BY triggerAtEpochMs ASC")
    suspend fun getForOccurrence(occurrenceId: String): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE deliveryState IN ('PENDING', 'SNOOZED') ORDER BY triggerAtEpochMs ASC")
    suspend fun getAllActive(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getById(id: String): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(reminder: ReminderEntity)

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Query("UPDATE reminders SET deliveryState = 'CANCELLED', updatedAtEpochMs = :updatedAtEpochMs WHERE occurrenceId = :occurrenceId AND deliveryState IN ('PENDING', 'SNOOZED')")
    suspend fun cancelForOccurrence(occurrenceId: String, updatedAtEpochMs: Long)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM reminders WHERE occurrenceId = :occurrenceId")
    suspend fun deleteForOccurrence(occurrenceId: String)
}
