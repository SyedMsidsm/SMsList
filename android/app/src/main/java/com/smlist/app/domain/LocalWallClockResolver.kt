package com.smlist.app.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Resolves local wall-clock schedules to concrete instants across DST and timezone changes:
 * - Travelling: local wall-clock "9:00 AM" stays 9:00 AM in the new zone.
 * - DST spring-forward gap (nonexistent local time): moves to the next valid local instant.
 * - DST fall-back overlap (repeated local time): resolves once (earlier offset), never twice.
 * - Date-only deadline reminder default: 9:00 AM local time (Decision D8).
 */
object LocalWallClockResolver {
    val DEFAULT_DATE_ONLY_REMINDER_TIME: LocalTime = LocalTime.of(9, 0)

    fun resolveInstant(localDateTime: LocalDateTime, zone: ZoneId): ZonedDateTime {
        val transition = zone.rules.getTransition(localDateTime)
        return when {
            transition != null && transition.isGap ->
                ZonedDateTime.ofInstant(transition.instant, zone)
            transition != null && transition.isOverlap ->
                localDateTime.atZone(zone).withEarlierOffsetAtOverlap()
            else ->
                localDateTime.atZone(zone)
        }
    }

    fun resolveDateOnlyReminder(
        date: LocalDate,
        zone: ZoneId,
        defaultTime: LocalTime = DEFAULT_DATE_ONLY_REMINDER_TIME,
    ): ZonedDateTime = resolveInstant(LocalDateTime.of(date, defaultTime), zone)
}
