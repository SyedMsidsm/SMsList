package com.smlist.app.data.db

import androidx.room.TypeConverter
import com.smlist.app.data.model.Importance
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.data.model.RepeatRuleType

class Converters {
    @TypeConverter fun fromImportance(value: Importance): String = value.name
    @TypeConverter fun toImportance(value: String): Importance = Importance.valueOf(value)

    @TypeConverter fun fromRepeatRuleType(value: RepeatRuleType): String = value.name
    @TypeConverter fun toRepeatRuleType(value: String): RepeatRuleType = RepeatRuleType.valueOf(value)

    @TypeConverter fun fromReminderAnchorType(value: ReminderAnchorType): String = value.name
    @TypeConverter fun toReminderAnchorType(value: String): ReminderAnchorType = ReminderAnchorType.valueOf(value)

    @TypeConverter fun fromReminderDeliveryState(value: ReminderDeliveryState): String = value.name
    @TypeConverter fun toReminderDeliveryState(value: String): ReminderDeliveryState = ReminderDeliveryState.valueOf(value)
}
