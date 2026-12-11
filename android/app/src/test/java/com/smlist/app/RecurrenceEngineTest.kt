package com.smlist.app

import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.model.RepeatRuleType
import com.smlist.app.domain.RecurrenceEngine
import com.smlist.app.domain.TodayProjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class RecurrenceEngineTest {
    @Test
    fun dailyTaskCompletingTodayLeavesTomorrowIntactAndMissedDaysGroupInOverdue() {
        val startDay = LocalDate.of(2026, 12, 6)
        val series = RecurringSeriesEntity(
            id = "ser-daily",
            ruleType = RepeatRuleType.DAILY,
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
        )
        val task = TaskEntity(
            id = "task-daily",
            title = "Daily walk",
            deadlineLocalDate = startDay.toString(),
            deadlineLocalTime = "18:00",
            seriesId = series.id,
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
        )

        val occs = RecurrenceEngine.materializeMissingOccurrences(
            task = task,
            series = series,
            existingDateIsos = emptySet(),
            today = startDay,
            nowEpochMs = 1000L,
            zone = ZoneOffset.UTC,
            lookaheadDays = 5,
        )
        assertEquals(6, occs.size)

        // Complete Dec 6 (today): Dec 7 must remain unfinished.
        val afterCompleteDec6 = occs.map {
            if (it.occurrenceDateIso == "2026-12-06") it.copy(completedAtEpochMs = 2000L) else it
        }
        val tomorrowAgenda = TodayProjection.agendaForDate(
            LocalDate.of(2026, 12, 7),
            listOf(task),
            afterCompleteDec6,
        )
        assertEquals(1, tomorrowAgenda.size)

        // Advance phone date forward two days to Dec 9 (leaving Dec 7 & Dec 8 missed).
        val dec9View = TodayProjection.build(
            tasks = listOf(task),
            seriesById = mapOf(series.id to series),
            occurrences = afterCompleteDec6,
            now = LocalDateTime.of(2026, 12, 9, 10, 0),
        )
        assertEquals(1, dec9View.overdueSeriesGroups.size)
        assertEquals(
            listOf("2026-12-07", "2026-12-08"),
            dec9View.overdueSeriesGroups.first().missedOccurrences.map { it.occurrenceDateIso },
        )
        // Dec 9 (today's occurrence) remains separate on Today.
        assertEquals("task-daily", dec9View.plan.recommended?.task?.id)
        assertEquals("2026-12-09", dec9View.plan.recommended?.task?.deadlineLocalDate)
    }

    @Test
    fun weekdaysMonthlyEveryNDaysAndEndDateGenerateExpectedDates() {
        val monWedFri = RecurrenceEngine.weekdayBit(DayOfWeek.MONDAY) or
            RecurrenceEngine.weekdayBit(DayOfWeek.WEDNESDAY) or
            RecurrenceEngine.weekdayBit(DayOfWeek.FRIDAY)

        val weekdayDates = RecurrenceEngine.generateDates(
            anchorDate = LocalDate.of(2026, 12, 7), // Monday
            series = RecurringSeriesEntity(
                ruleType = RepeatRuleType.WEEKDAYS,
                weekdaysMask = monWedFri,
                endDateIso = "2026-12-13",
                createdAtEpochMs = 1,
                updatedAtEpochMs = 1,
            ),
            throughDate = LocalDate.of(2026, 12, 31),
        )
        assertEquals(
            listOf(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 11)),
            weekdayDates,
        )

        // Monthly from Jan 31 clamps cleanly to Feb 28 and Mar 31.
        val monthlyDates = RecurrenceEngine.generateDates(
            anchorDate = LocalDate.of(2026, 1, 31),
            series = RecurringSeriesEntity(
                ruleType = RepeatRuleType.MONTHLY,
                createdAtEpochMs = 1,
                updatedAtEpochMs = 1,
            ),
            throughDate = LocalDate.of(2026, 4, 1),
        )
        assertEquals(
            listOf(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)),
            monthlyDates,
        )

        val every3 = RecurrenceEngine.generateDates(
            anchorDate = LocalDate.of(2026, 12, 1),
            series = RecurringSeriesEntity(
                ruleType = RepeatRuleType.EVERY_N_DAYS,
                intervalDays = 3,
                createdAtEpochMs = 1,
                updatedAtEpochMs = 1,
            ),
            throughDate = LocalDate.of(2026, 12, 10),
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 4),
                LocalDate.of(2026, 12, 7),
                LocalDate.of(2026, 12, 10),
            ),
            every3,
        )
    }

    @Test
    fun materializationSkipsExistingDatesToPreventDuplicates() {
        val day = LocalDate.of(2026, 12, 6)
        val series = RecurringSeriesEntity(
            id = "ser-1",
            ruleType = RepeatRuleType.DAILY,
            createdAtEpochMs = 1,
            updatedAtEpochMs = 1,
        )
        val task = TaskEntity(
            id = "t-1",
            title = "Stretch",
            deadlineLocalDate = day.toString(),
            seriesId = series.id,
            createdAtEpochMs = 1,
            updatedAtEpochMs = 1,
        )
        val first = RecurrenceEngine.materializeMissingOccurrences(
            task = task,
            series = series,
            existingDateIsos = emptySet(),
            today = day,
            nowEpochMs = 1,
            lookaheadDays = 2,
        )
        val second = RecurrenceEngine.materializeMissingOccurrences(
            task = task,
            series = series,
            existingDateIsos = first.map { it.occurrenceDateIso }.toSet(),
            today = day,
            nowEpochMs = 2,
            lookaheadDays = 2,
        )
        assertEquals(3, first.size)
        assertTrue(second.isEmpty())
    }

    @Test
    fun deletedOccurrenceDateIsNotRecreatedOnRematerialization() {
        val day = LocalDate.of(2026, 12, 6)
        val series = RecurringSeriesEntity(
            id = "ser-del",
            ruleType = RepeatRuleType.DAILY,
            createdAtEpochMs = 1,
            updatedAtEpochMs = 1,
        )
        val task = TaskEntity(
            id = "t-del",
            title = "Journal",
            deadlineLocalDate = day.toString(),
            seriesId = series.id,
            createdAtEpochMs = 1,
            updatedAtEpochMs = 1,
        )
        val occs = RecurrenceEngine.materializeMissingOccurrences(
            task = task,
            series = series,
            existingDateIsos = emptySet(),
            today = day,
            nowEpochMs = 1,
            lookaheadDays = 2,
        )
        // Soft-delete Dec 6 occurrence only; its date stays in getAllForSeries() so it is never re-generated.
        val withDeleted = occs.map {
            if (it.occurrenceDateIso == "2026-12-06") it.copy(deletedAtEpochMs = 500L) else it
        }
        val rematerialized = RecurrenceEngine.materializeMissingOccurrences(
            task = task,
            series = series,
            existingDateIsos = withDeleted.map { it.occurrenceDateIso }.toSet(),
            today = day,
            nowEpochMs = 600L,
            lookaheadDays = 2,
        )
        assertTrue(rematerialized.isEmpty())
        val view = TodayProjection.build(
            tasks = listOf(task),
            seriesById = mapOf(series.id to series),
            occurrences = withDeleted,
            now = LocalDateTime.of(2026, 12, 6, 10, 0),
        )
        assertEquals(null, view.plan.recommended)
    }
}
