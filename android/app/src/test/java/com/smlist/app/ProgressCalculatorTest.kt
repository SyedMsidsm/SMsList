package com.smlist.app

import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.domain.ProgressCalculator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class ProgressCalculatorTest {
    private val utc = ZoneOffset.UTC
    private fun epoch(date: LocalDate, hour: Int = 12): Long =
        LocalDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, 0)
            .toInstant(utc)
            .toEpochMilli()

    @Test
    fun countsSingleTaskOnceEvenWhenPrimaryOccurrenceAlsoHasCompletionTimestamp() {
        val today = LocalDate.of(2026, 12, 11) // Friday
        val doneMs = epoch(today, 14)

        val singleTask = TaskEntity(
            id = "single-1",
            title = "Pay bill",
            estimatedMinutes = 45,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = doneMs,
            completedAtEpochMs = doneMs,
        )
        // Primary single-task occurrence (seriesId == null) also marked completed by notification Done.
        val primaryOcc = TaskOccurrenceEntity(
            id = "occ-single-1",
            taskId = singleTask.id,
            seriesId = null,
            occurrenceDateIso = today.toString(),
            completedAtEpochMs = doneMs,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = doneMs,
        )

        val summary = ProgressCalculator.compute(listOf(singleTask), listOf(primaryOcc), today, utc)
        assertEquals(1, summary.weekTotal)
        assertEquals(1, summary.completedHistory.size)
        assertEquals(1, summary.days.first { it.date == today }.count)
    }

    @Test
    fun countsEachRecurringOccurrenceOnceOnItsCompletionDateAndReopeningCorrectsCount() {
        val today = LocalDate.of(2026, 12, 11) // Friday; week is Mon Dec 7 .. Sun Dec 13
        val mon = LocalDate.of(2026, 12, 7)
        val lastWeek = LocalDate.of(2026, 12, 5)

        val recTask = TaskEntity(
            id = "rec-1",
            title = "Walk",
            seriesId = "ser-1",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        val occLastWeek = TaskOccurrenceEntity(
            id = "occ-old",
            taskId = recTask.id,
            seriesId = "ser-1",
            occurrenceDateIso = lastWeek.toString(),
            completedAtEpochMs = epoch(lastWeek),
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        val occMon = TaskOccurrenceEntity(
            id = "occ-mon",
            taskId = recTask.id,
            seriesId = "ser-1",
            occurrenceDateIso = mon.toString(),
            completedAtEpochMs = epoch(mon),
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        val occFri = TaskOccurrenceEntity(
            id = "occ-fri",
            taskId = recTask.id,
            seriesId = "ser-1",
            occurrenceDateIso = today.toString(),
            completedAtEpochMs = epoch(today),
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )

        val summary = ProgressCalculator.compute(
            tasks = listOf(recTask),
            occurrences = listOf(occLastWeek, occMon, occFri),
            today = today,
            zone = utc,
        )
        assertEquals(2, summary.weekTotal)
        assertEquals(3, summary.completedHistory.size)
        assertEquals(1, summary.days.first { it.date == mon }.count)
        assertEquals(1, summary.days.first { it.date == today }.count)

        // Reopen Friday's occurrence -> weekTotal drops to 1.
        val afterReopen = ProgressCalculator.compute(
            tasks = listOf(recTask),
            occurrences = listOf(occLastWeek, occMon, occFri.copy(completedAtEpochMs = null)),
            today = today,
            zone = utc,
        )
        assertEquals(1, afterReopen.weekTotal)
        assertEquals(2, afterReopen.completedHistory.size)
    }

    @Test
    fun softDeletedTasksAreExcludedFromHistoryAndWeeklyTotal() {
        val today = LocalDate.of(2026, 12, 11)
        val deletedDone = TaskEntity(
            id = "t-del",
            title = "Ghost",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
            completedAtEpochMs = epoch(today),
            deletedAtEpochMs = epoch(today, 15),
        )
        val summary = ProgressCalculator.compute(listOf(deletedDone), emptyList(), today, utc)
        assertEquals(0, summary.weekTotal)
        assertEquals(0, summary.completedHistory.size)
    }
}
