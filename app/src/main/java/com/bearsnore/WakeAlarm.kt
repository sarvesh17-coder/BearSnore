package com.bearsnore

data class WakeAlarm(
    val id: Long,
    val label: String,
    val hour: Int,
    val minute: Int,
    val repeatDays: Set<Int>,
    val enabled: Boolean,
    val soundUri: String? = null,
    val shakeDurationSeconds: Int = DEFAULT_SHAKE_DURATION_SECONDS
) {
    val repeats: Boolean
        get() = repeatDays.isNotEmpty()

    companion object {
        const val DEFAULT_SHAKE_DURATION_SECONDS = 10
        const val MIN_SHAKE_DURATION_SECONDS = 5
        const val MAX_SHAKE_DURATION_SECONDS = 60
    }
}
