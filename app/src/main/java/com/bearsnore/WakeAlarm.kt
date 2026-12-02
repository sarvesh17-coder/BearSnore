package com.bearsnore

data class WakeAlarm(
    val id: Long,
    val label: String,
    val hour: Int,
    val minute: Int,
    val repeatDays: Set<Int>,
    val enabled: Boolean,
    val soundUri: String? = null
) {
    val repeats: Boolean
        get() = repeatDays.isNotEmpty()
}
