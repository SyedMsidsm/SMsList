package com.smlist.app.data.model

enum class Importance {
    HIGH,
    MEDIUM,
    LOW,
}

enum class RepeatRuleType {
    DAILY,
    WEEKDAYS,
    WEEKLY,
}

enum class ReminderAnchorType {
    START,
    DEADLINE,
    CUSTOM,
}

enum class ReminderDeliveryState {
    PENDING,
    DELIVERED,
    SNOOZED,
    CANCELLED,
}
