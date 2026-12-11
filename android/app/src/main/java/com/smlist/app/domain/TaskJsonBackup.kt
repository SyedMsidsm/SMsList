package com.smlist.app.domain

import androidx.room.withTransaction
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.data.model.RepeatRuleType
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
    val categories: List<CategoryEntity>,
    val recurringSeries: List<RecurringSeriesEntity>,
    val tasks: List<TaskEntity>,
    val occurrences: List<TaskOccurrenceEntity>,
    val reminders: List<ReminderEntity>,
)

sealed interface BackupParseResult {
    data class Success(val payload: BackupPayload) : BackupParseResult
    data class Failure(val reason: String) : BackupParseResult
}

data class ImportSummary(
    val tasksCount: Int,
    val categoriesCount: Int,
    val occurrencesCount: Int,
    val remindersCount: Int,
)

/**
 * Decision D5 (owner-approved): Manual, 100% offline JSON export & import.
 * Uses Android's built-in org.json with zero network calls and zero background sync.
 */
object TaskJsonBackup {
    const val SCHEMA_VERSION = 1

    fun exportToJson(payload: BackupPayload, exportedAtEpochMs: Long = System.currentTimeMillis()): String {
        val liveTasks = payload.tasks.filter { it.deletedAtEpochMs == null }
        val liveTaskIds = liveTasks.map { it.id }.toSet()
        val liveSeriesIds = liveTasks.mapNotNull { it.seriesId }.toSet()
        val liveSeries = payload.recurringSeries.filter { it.id in liveSeriesIds }
        val liveOccurrences = payload.occurrences.filter { it.taskId in liveTaskIds }
        val liveOccIds = liveOccurrences.map { it.id }.toSet()
        val liveReminders = payload.reminders.filter { it.occurrenceId in liveOccIds }

        val root = JSONObject().apply {
            put("app", "Sms List")
            put("schemaVersion", SCHEMA_VERSION)
            put("exportedAtEpochMs", exportedAtEpochMs)
            put(
                "categories",
                JSONArray().apply {
                    payload.categories.forEach { cat ->
                        put(
                            JSONObject().apply {
                                put("id", cat.id)
                                put("name", cat.name)
                                put("createdAtEpochMs", cat.createdAtEpochMs)
                                put("updatedAtEpochMs", cat.updatedAtEpochMs)
                            },
                        )
                    }
                },
            )
            put(
                "recurringSeries",
                JSONArray().apply {
                    liveSeries.forEach { s ->
                        put(
                            JSONObject().apply {
                                put("id", s.id)
                                put("ruleType", s.ruleType.name)
                                put("weekdaysMask", s.weekdaysMask)
                                putNullableInt("intervalDays", s.intervalDays)
                                putNullableString("endDateIso", s.endDateIso)
                                put("createdAtEpochMs", s.createdAtEpochMs)
                                put("updatedAtEpochMs", s.updatedAtEpochMs)
                            },
                        )
                    }
                },
            )
            put(
                "tasks",
                JSONArray().apply {
                    liveTasks.forEach { t ->
                        put(
                            JSONObject().apply {
                                put("id", t.id)
                                put("title", t.title)
                                put("notes", t.notes)
                                putNullableString("categoryId", t.categoryId)
                                put("importance", t.importance.name)
                                putNullableInt("estimatedMinutes", t.estimatedMinutes)
                                putNullableString("startLocalDateTime", t.startLocalDateTime)
                                putNullableString("deadlineLocalDate", t.deadlineLocalDate)
                                putNullableString("deadlineLocalTime", t.deadlineLocalTime)
                                putNullableString("seriesId", t.seriesId)
                                put("isPinned", t.isPinned)
                                put("createdAtEpochMs", t.createdAtEpochMs)
                                put("updatedAtEpochMs", t.updatedAtEpochMs)
                                putNullableLong("completedAtEpochMs", t.completedAtEpochMs)
                            },
                        )
                    }
                },
            )
            put(
                "occurrences",
                JSONArray().apply {
                    liveOccurrences.forEach { o ->
                        put(
                            JSONObject().apply {
                                put("id", o.id)
                                put("taskId", o.taskId)
                                putNullableString("seriesId", o.seriesId)
                                put("occurrenceDateIso", o.occurrenceDateIso)
                                putNullableString("startLocalDateTime", o.startLocalDateTime)
                                putNullableString("deadlineLocalDate", o.deadlineLocalDate)
                                putNullableString("deadlineLocalTime", o.deadlineLocalTime)
                                putNullableLong("completedAtEpochMs", o.completedAtEpochMs)
                                putNullableLong("deletedAtEpochMs", o.deletedAtEpochMs)
                                put("createdAtEpochMs", o.createdAtEpochMs)
                                put("updatedAtEpochMs", o.updatedAtEpochMs)
                            },
                        )
                    }
                },
            )
            put(
                "reminders",
                JSONArray().apply {
                    liveReminders.forEach { r ->
                        put(
                            JSONObject().apply {
                                put("id", r.id)
                                put("occurrenceId", r.occurrenceId)
                                put("anchorType", r.anchorType.name)
                                put("offsetMinutes", r.offsetMinutes)
                                putNullableString("customLocalDateTime", r.customLocalDateTime)
                                put("triggerAtEpochMs", r.triggerAtEpochMs)
                                putNullableLong("snoozedUntilEpochMs", r.snoozedUntilEpochMs)
                                put("deliveryState", r.deliveryState.name)
                                put("createdAtEpochMs", r.createdAtEpochMs)
                                put("updatedAtEpochMs", r.updatedAtEpochMs)
                            },
                        )
                    }
                },
            )
        }
        return root.toString(2)
    }

    fun parseFromJson(jsonText: String): BackupParseResult {
        if (jsonText.isBlank()) {
            return BackupParseResult.Failure("Selected file is empty.")
        }
        return try {
            val root = JSONObject(jsonText)
            val version = root.optInt("schemaVersion", -1)
            if (version != SCHEMA_VERSION) {
                return BackupParseResult.Failure(
                    "Unsupported backup file (expected schemaVersion $SCHEMA_VERSION).",
                )
            }

            val categories = mutableListOf<CategoryEntity>()
            val catArr = root.optJSONArray("categories") ?: JSONArray()
            for (i in 0 until catArr.length()) {
                val obj = catArr.getJSONObject(i)
                val id = obj.getString("id").trim()
                val name = obj.getString("name").trim()
                if (id.isEmpty() || name.isEmpty()) continue
                categories += CategoryEntity(
                    id = id,
                    name = name,
                    createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
                    updatedAtEpochMs = obj.optLong("updatedAtEpochMs", 0L),
                )
            }
            val validCategoryIds = categories.map { it.id }.toSet()

            val seriesList = mutableListOf<RecurringSeriesEntity>()
            val serArr = root.optJSONArray("recurringSeries") ?: JSONArray()
            for (i in 0 until serArr.length()) {
                val obj = serArr.getJSONObject(i)
                val id = obj.getString("id").trim()
                if (id.isEmpty()) continue
                seriesList += RecurringSeriesEntity(
                    id = id,
                    ruleType = RepeatRuleType.valueOf(obj.getString("ruleType")),
                    weekdaysMask = obj.optInt("weekdaysMask", 0),
                    intervalDays = obj.optNullableInt("intervalDays"),
                    endDateIso = obj.optNullableString("endDateIso"),
                    createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
                    updatedAtEpochMs = obj.optLong("updatedAtEpochMs", 0L),
                )
            }
            val validSeriesIds = seriesList.map { it.id }.toSet()

            val tasks = mutableListOf<TaskEntity>()
            val taskArr = root.optJSONArray("tasks")
                ?: return BackupParseResult.Failure("Backup file is missing the tasks array.")
            for (i in 0 until taskArr.length()) {
                val obj = taskArr.getJSONObject(i)
                val id = obj.getString("id").trim()
                val title = obj.getString("title").trim()
                if (id.isEmpty() || title.isEmpty()) {
                    return BackupParseResult.Failure("Backup file contains a task with an empty title or ID.")
                }
                val rawCatId = obj.optNullableString("categoryId")
                val rawSeriesId = obj.optNullableString("seriesId")
                tasks += TaskEntity(
                    id = id,
                    title = title,
                    notes = obj.optString("notes", ""),
                    categoryId = rawCatId?.takeIf { it in validCategoryIds },
                    importance = Importance.valueOf(obj.optString("importance", Importance.MEDIUM.name)),
                    estimatedMinutes = obj.optNullableInt("estimatedMinutes"),
                    startLocalDateTime = obj.optNullableString("startLocalDateTime"),
                    deadlineLocalDate = obj.optNullableString("deadlineLocalDate"),
                    deadlineLocalTime = obj.optNullableString("deadlineLocalTime"),
                    seriesId = rawSeriesId?.takeIf { it in validSeriesIds },
                    isPinned = obj.optBoolean("isPinned", false),
                    createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
                    updatedAtEpochMs = obj.optLong("updatedAtEpochMs", 0L),
                    completedAtEpochMs = obj.optNullableLong("completedAtEpochMs"),
                    deletedAtEpochMs = null,
                )
            }
            val validTaskIds = tasks.map { it.id }.toSet()

            val occurrences = mutableListOf<TaskOccurrenceEntity>()
            val occArr = root.optJSONArray("occurrences") ?: JSONArray()
            for (i in 0 until occArr.length()) {
                val obj = occArr.getJSONObject(i)
                val id = obj.getString("id").trim()
                val taskId = obj.getString("taskId").trim()
                if (id.isEmpty() || taskId !in validTaskIds) continue
                val rawSeriesId = obj.optNullableString("seriesId")
                occurrences += TaskOccurrenceEntity(
                    id = id,
                    taskId = taskId,
                    seriesId = rawSeriesId?.takeIf { it in validSeriesIds },
                    occurrenceDateIso = obj.getString("occurrenceDateIso"),
                    startLocalDateTime = obj.optNullableString("startLocalDateTime"),
                    deadlineLocalDate = obj.optNullableString("deadlineLocalDate"),
                    deadlineLocalTime = obj.optNullableString("deadlineLocalTime"),
                    completedAtEpochMs = obj.optNullableLong("completedAtEpochMs"),
                    deletedAtEpochMs = obj.optNullableLong("deletedAtEpochMs"),
                    createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
                    updatedAtEpochMs = obj.optLong("updatedAtEpochMs", 0L),
                )
            }
            val validOccIds = occurrences.map { it.id }.toSet()

            val reminders = mutableListOf<ReminderEntity>()
            val remArr = root.optJSONArray("reminders") ?: JSONArray()
            for (i in 0 until remArr.length()) {
                val obj = remArr.getJSONObject(i)
                val id = obj.getString("id").trim()
                val occId = obj.getString("occurrenceId").trim()
                if (id.isEmpty() || occId !in validOccIds) continue
                reminders += ReminderEntity(
                    id = id,
                    occurrenceId = occId,
                    anchorType = ReminderAnchorType.valueOf(obj.getString("anchorType")),
                    offsetMinutes = obj.optInt("offsetMinutes", 0),
                    customLocalDateTime = obj.optNullableString("customLocalDateTime"),
                    triggerAtEpochMs = obj.getLong("triggerAtEpochMs"),
                    snoozedUntilEpochMs = obj.optNullableLong("snoozedUntilEpochMs"),
                    deliveryState = ReminderDeliveryState.valueOf(obj.getString("deliveryState")),
                    createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
                    updatedAtEpochMs = obj.optLong("updatedAtEpochMs", 0L),
                )
            }

            BackupParseResult.Success(
                BackupPayload(
                    categories = categories,
                    recurringSeries = seriesList,
                    tasks = tasks,
                    occurrences = occurrences,
                    reminders = reminders,
                ),
            )
        } catch (_: Exception) {
            BackupParseResult.Failure("Could not read this JSON backup file. Check that it was exported by Sms List.")
        }
    }

    suspend fun exportFromDatabase(db: SmsListDatabase): String {
        val payload = BackupPayload(
            categories = db.categoryDao().getAll(),
            recurringSeries = db.recurringSeriesDao().getAll(),
            tasks = db.taskDao().getAllActiveTasks(),
            occurrences = db.occurrenceDao().getAllActive(),
            reminders = db.reminderDao().getAll(),
        )
        return exportToJson(payload)
    }

    suspend fun importIntoDatabase(db: SmsListDatabase, payload: BackupPayload): ImportSummary {
        db.withTransaction {
            // Reconcile category name uniqueness so importing into a non-empty DB never hits UNIQUE(name).
            val existingByName = db.categoryDao().getAll().associateBy { it.name.lowercase() }
            val remappedCategoryId = mutableMapOf<String, String>()
            val categoriesToUpsert = mutableListOf<CategoryEntity>()
            payload.categories.forEach { incoming ->
                val clash = existingByName[incoming.name.lowercase()]
                if (clash != null && clash.id != incoming.id) {
                    remappedCategoryId[incoming.id] = clash.id
                } else {
                    categoriesToUpsert += incoming
                }
            }
            if (categoriesToUpsert.isNotEmpty()) {
                db.categoryDao().upsertAll(categoriesToUpsert)
            }
            if (payload.recurringSeries.isNotEmpty()) {
                db.recurringSeriesDao().upsertAll(payload.recurringSeries)
            }
            val fixedTasks = payload.tasks.map { task ->
                val mappedCat = task.categoryId?.let { remappedCategoryId[it] ?: it }
                if (mappedCat != task.categoryId) task.copy(categoryId = mappedCat) else task
            }
            if (fixedTasks.isNotEmpty()) {
                db.taskDao().upsertAll(fixedTasks)
            }
            if (payload.occurrences.isNotEmpty()) {
                db.occurrenceDao().upsertAll(payload.occurrences)
            }
            if (payload.reminders.isNotEmpty()) {
                db.reminderDao().upsertAll(payload.reminders)
            }
        }
        return ImportSummary(
            tasksCount = payload.tasks.size,
            categoriesCount = payload.categories.size,
            occurrencesCount = payload.occurrences.size,
            remindersCount = payload.reminders.size,
        )
    }

    private fun JSONObject.putNullableString(key: String, value: String?) {
        if (value != null) put(key, value) else put(key, JSONObject.NULL)
    }

    private fun JSONObject.putNullableInt(key: String, value: Int?) {
        if (value != null) put(key, value) else put(key, JSONObject.NULL)
    }

    private fun JSONObject.putNullableLong(key: String, value: Long?) {
        if (value != null) put(key, value) else put(key, JSONObject.NULL)
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key)

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)
}
