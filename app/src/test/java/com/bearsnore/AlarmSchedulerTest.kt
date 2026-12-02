package com.bearsnore

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class AlarmSchedulerTest {
    @Test
    fun oneTimeAlarmUsesTodayWhenItsTimeIsStillAhead() {
        val now = calendar(2026, Calendar.JANUARY, 5, 6, 30)
        val alarm = alarm(hour = 7, minute = 15)

        assertEquals(
            calendar(2026, Calendar.JANUARY, 5, 7, 15).timeInMillis,
            AlarmScheduler.nextTriggerTime(alarm, now.timeInMillis)
        )
    }

    @Test
    fun oneTimeAlarmMovesToTomorrowAfterItsTimePasses() {
        val now = calendar(2026, Calendar.JANUARY, 5, 7, 16)
        val alarm = alarm(hour = 7, minute = 15)

        assertEquals(
            calendar(2026, Calendar.JANUARY, 6, 7, 15).timeInMillis,
            AlarmScheduler.nextTriggerTime(alarm, now.timeInMillis)
        )
    }

    @Test
    fun repeatingAlarmChoosesTheNextSelectedWeekday() {
        val now = calendar(2026, Calendar.JANUARY, 5, 8, 30)
        val today = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val tomorrow = (today + 1) % 7
        val alarm = alarm(hour = 9, minute = 0, repeatDays = setOf(tomorrow))

        assertEquals(
            calendar(2026, Calendar.JANUARY, 6, 9, 0).timeInMillis,
            AlarmScheduler.nextTriggerTime(alarm, now.timeInMillis)
        )
    }

    @Test
    fun repeatingAlarmWaitsAWeekWhenTodayHasAlreadyPassed() {
        val now = calendar(2026, Calendar.JANUARY, 5, 8, 30)
        val today = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val alarm = alarm(hour = 8, minute = 0, repeatDays = setOf(today))

        assertEquals(
            calendar(2026, Calendar.JANUARY, 12, 8, 0).timeInMillis,
            AlarmScheduler.nextTriggerTime(alarm, now.timeInMillis)
        )
    }

    private fun alarm(
        hour: Int,
        minute: Int,
        repeatDays: Set<Int> = emptySet()
    ) = WakeAlarm(1L, "Wake up", hour, minute, repeatDays, enabled = true)

    private fun calendar(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }
}
