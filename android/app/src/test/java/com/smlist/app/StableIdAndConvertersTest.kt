package com.smlist.app

import com.smlist.app.data.db.Converters
import com.smlist.app.data.db.newStableId
import com.smlist.app.data.model.Importance
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.data.model.RepeatRuleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StableIdAndConvertersTest {
    @Test
    fun stableIdsAreUniqueAndNonBlank() {
        val ids = (1..100).map { newStableId() }
        assertTrue(ids.all { it.isNotBlank() })
        assertEquals(100, ids.toSet().size)
        assertNotEquals(newStableId(), newStableId())
    }

    @Test
    fun enumConvertersRoundTripEveryValue() {
        val converters = Converters()
        Importance.entries.forEach {
            assertEquals(it, converters.toImportance(converters.fromImportance(it)))
        }
        RepeatRuleType.entries.forEach {
            assertEquals(it, converters.toRepeatRuleType(converters.fromRepeatRuleType(it)))
        }
        ReminderAnchorType.entries.forEach {
            assertEquals(it, converters.toReminderAnchorType(converters.fromReminderAnchorType(it)))
        }
        ReminderDeliveryState.entries.forEach {
            assertEquals(it, converters.toReminderDeliveryState(converters.fromReminderDeliveryState(it)))
        }
    }
}
