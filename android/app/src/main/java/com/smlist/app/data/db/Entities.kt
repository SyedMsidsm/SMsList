package com.smlist.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.smlist.app.data.model.Importance
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.data.model.RepeatRuleType
import java.util.UUID

fun newStableId(): String = UUID.randomUUID().toString()

@Entity(
    tableName = "categories",
    indices = [Index(value = ["name"], unique = true)],
)
data class CategoryEntity(
    @PrimaryKey val id: String = newStableId(),
    val name: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "recurring_series")
data class RecurringSeriesEntity(
    @PrimaryKey val id: String = newStableId(),
    val ruleType: RepeatRuleType,
    /** Bitmask for ISO weekdays (Mon = bit 0 .. Sun = bit 6) when ruleType == WEEKDAYS. */
    val weekdaysMask: Int = 0,
    val intervalDays: Int? = null,
    /** Local ISO date YYYY-MM-DD when the series stops generating occurrences, or null if open-ended. */
    val endDateIso: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = RecurringSeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["seriesId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["categoryId"]),
        Index(value = ["seriesId"]),
        Index(value = ["deletedAtEpochMs"]),
    ],
)
data class TaskEntity(
    @PrimaryKey val id: String = newStableId(),
    val title: String,
    val notes: String = "",
    val categoryId: String? = null,
    val importance: Importance = Importance.MEDIUM,
    val estimatedMinutes: Int? = null,
    /** Local wall-clock ISO string YYYY-MM-DDTHH:MM (no fixed zone). */
    val startLocalDateTime: String? = null,
    /** Local ISO date YYYY-MM-DD. */
    val deadlineLocalDate: String? = null,
    /** Local ISO time HH:MM, or null for a date-only deadline. */
    val deadlineLocalTime: String? = null,
    val seriesId: String? = null,
    val isPinned: Boolean = false,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val completedAtEpochMs: Long? = null,
    /** Non-null only during the internal two-step Undo delete window. */
    val deletedAtEpochMs: Long? = null,
)

@Entity(
    tableName = "task_occurrences",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = RecurringSeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["seriesId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["taskId"]),
        Index(value = ["seriesId", "occurrenceDateIso"], unique = true),
    ],
)
data class TaskOccurrenceEntity(
    @PrimaryKey val id: String = newStableId(),
    val taskId: String,
    val seriesId: String? = null,
    /** Local ISO date YYYY-MM-DD identifying this occurrence (prevents DST/timezone duplicates). */
    val occurrenceDateIso: String,
    val startLocalDateTime: String? = null,
    val deadlineLocalDate: String? = null,
    val deadlineLocalTime: String? = null,
    val completedAtEpochMs: Long? = null,
    val deletedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = TaskOccurrenceEntity::class,
            parentColumns = ["id"],
            childColumns = ["occurrenceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["occurrenceId"]),
        Index(value = ["deliveryState", "triggerAtEpochMs"]),
    ],
)
data class ReminderEntity(
    @PrimaryKey val id: String = newStableId(),
    val occurrenceId: String,
    val anchorType: ReminderAnchorType,
    /** Minutes before the anchor (0 = at anchor). */
    val offsetMinutes: Int = 0,
    val customLocalDateTime: String? = null,
    val triggerAtEpochMs: Long,
    val snoozedUntilEpochMs: Long? = null,
    val deliveryState: ReminderDeliveryState = ReminderDeliveryState.PENDING,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)
