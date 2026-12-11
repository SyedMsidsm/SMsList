package com.smlist.app

import com.smlist.app.domain.LocalWallClockResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class LocalWallClockResolverTest {
    @Test
    fun springForwardNonexistentLocalTimeResolvesToNextValidLocalInstant() {
        // America/New_York springs forward on 2026-03-08: 02:00 EST -> 03:00 EDT (02:30 does not exist).
        val ny = ZoneId.of("America/New_York")
        val resolved = LocalWallClockResolver.resolveInstant(LocalDateTime.of(2026, 3, 8, 2, 30), ny)
        assertEquals(LocalTime.of(3, 0), resolved.toLocalTime())
        assertEquals(ZoneOffset.ofHours(-4), resolved.offset)
    }

    @Test
    fun fallBackRepeatedLocalTimeResolvesDeterministicallyOnce() {
        // America/New_York falls back on 2026-11-01: 01:30 occurs twice (EDT -04:00 then EST -05:00).
        val ny = ZoneId.of("America/New_York")
        val resolved = LocalWallClockResolver.resolveInstant(LocalDateTime.of(2026, 11, 1, 1, 30), ny)
        assertEquals(LocalTime.of(1, 30), resolved.toLocalTime())
        assertEquals(ZoneOffset.ofHours(-4), resolved.offset)
    }

    @Test
    fun travellingTimezoneChangeKeepsLocalWallClockNineAm() {
        val date = LocalDate.of(2026, 12, 8)
        val india = LocalWallClockResolver.resolveDateOnlyReminder(date, ZoneId.of("Asia/Kolkata"))
        val newYork = LocalWallClockResolver.resolveDateOnlyReminder(date, ZoneId.of("America/New_York"))

        // Both resolve to 9:00 AM local time (D8), at different UTC instants.
        assertEquals(LocalTime.of(9, 0), india.toLocalTime())
        assertEquals(LocalTime.of(9, 0), newYork.toLocalTime())
        assertNotEquals(india.toInstant(), newYork.toInstant())
    }
}
