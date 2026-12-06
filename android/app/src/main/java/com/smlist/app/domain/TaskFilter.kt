package com.smlist.app.domain

import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.model.Importance

sealed interface CategoryFilter {
    data object All : CategoryFilter
    data object Uncategorized : CategoryFilter
    data class Specific(val categoryId: String) : CategoryFilter
}

object TaskFilter {
    fun apply(
        tasks: List<TaskEntity>,
        query: String,
        importance: Importance?,
        categoryFilter: CategoryFilter,
    ): List<TaskEntity> {
        val trimmedQuery = query.trim()
        return tasks.filter { task ->
            val matchesQuery = trimmedQuery.isEmpty() ||
                task.title.contains(trimmedQuery, ignoreCase = true) ||
                task.notes.contains(trimmedQuery, ignoreCase = true)

            val matchesImportance = importance == null || task.importance == importance

            val matchesCategory = when (categoryFilter) {
                CategoryFilter.All -> true
                CategoryFilter.Uncategorized -> task.categoryId == null
                is CategoryFilter.Specific -> task.categoryId == categoryFilter.categoryId
            }

            matchesQuery && matchesImportance && matchesCategory
        }
    }
}
