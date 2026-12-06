package com.smlist.app

import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.domain.CategoryFilter
import com.smlist.app.domain.TaskFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskFilterTest {
    private val sample = listOf(
        TaskEntity(
            id = "1",
            title = "Review biology notes",
            notes = "Chapter 4 cells",
            categoryId = "cat-study",
            importance = Importance.HIGH,
            createdAtEpochMs = 1,
            updatedAtEpochMs = 1,
        ),
        TaskEntity(
            id = "2",
            title = "Buy groceries",
            notes = "Milk and eggs",
            categoryId = null,
            importance = Importance.LOW,
            createdAtEpochMs = 2,
            updatedAtEpochMs = 2,
        ),
        TaskEntity(
            id = "3",
            title = "Send update",
            notes = "Mention biology timeline",
            categoryId = "cat-work",
            importance = Importance.MEDIUM,
            createdAtEpochMs = 3,
            updatedAtEpochMs = 3,
        ),
    )

    @Test
    fun searchesTitleAndNotesCaseInsensitively() {
        val result = TaskFilter.apply(sample, query = "BIOLOGY", importance = null, categoryFilter = CategoryFilter.All)
        assertEquals(listOf("1", "3"), result.map { it.id })
    }

    @Test
    fun filtersByCategoryIncludingUncategorized() {
        val uncat = TaskFilter.apply(sample, query = "", importance = null, categoryFilter = CategoryFilter.Uncategorized)
        assertEquals(listOf("2"), uncat.map { it.id })

        val study = TaskFilter.apply(sample, query = "", importance = null, categoryFilter = CategoryFilter.Specific("cat-study"))
        assertEquals(listOf("1"), study.map { it.id })
    }

    @Test
    fun combinesQueryImportanceAndCategoryFilters() {
        val result = TaskFilter.apply(
            tasks = sample,
            query = "biology",
            importance = Importance.HIGH,
            categoryFilter = CategoryFilter.Specific("cat-study"),
        )
        assertEquals(listOf("1"), result.map { it.id })
    }
}
