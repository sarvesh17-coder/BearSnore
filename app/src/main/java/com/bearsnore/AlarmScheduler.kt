package com.bearsnore

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.util.Calendar

object AlarmScheduler {
    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
    }

    fun schedule(context: Context, alarm: WakeAlarm) {
        if (!alarm.enabled) {
            cancel(context, alarm.id)
            return
        }
        if (!canScheduleExactAlarms(context)) return

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val showIntent = PendingIntent.getActivity(
            context,
            alarm.id.toInt(),
            Intent(context, MainActivity::class.java)
                .setData(Uri.parse("bearsnore://show/${alarm.id}")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAlarmClock(
            AlarmManager.AlarmClockInfo(nextTriggerTime(alarm, System.currentTimeMillis()), showIntent),
            alarmPendingIntent(context, alarm.id)
        )
    }

    fun cancel(context: Context, alarmId: Long) {
        context.getSystemService(AlarmManager::class.java)
            .cancel(alarmPendingIntent(context, alarmId))
    }

    fun cancelLegacyAlarm(context: Context) {
        val legacyIntent = PendingIntent.getBroadcast(
            context,
            LEGACY_ALARM_REQUEST,
            Intent(context, AlarmReceiver::class.java).setAction(MainActivity.ACTION_START_ALARM),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(legacyIntent)
    }

    fun nextTriggerTime(alarm: WakeAlarm, nowMillis: Long): Long {
        val now = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (!alarm.repeats) {
            val candidate = (now.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, alarm.hour)
                set(Calendar.MINUTE, alarm.minute)
            }
            if (candidate.timeInMillis <= nowMillis) candidate.add(Calendar.DAY_OF_YEAR, 1)
            return candidate.timeInMillis
        }

        for (daysAhead in 0..7) {
            val candidate = (now.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, daysAhead)
                set(Calendar.HOUR_OF_DAY, alarm.hour)
                set(Calendar.MINUTE, alarm.minute)
            }
            val mondayBasedDay = (candidate.get(Calendar.DAY_OF_WEEK) + 5) % 7
            if (mondayBasedDay in alarm.repeatDays && candidate.timeInMillis > nowMillis) {
                return candidate.timeInMillis
            }
        }
        error("No upcoming alarm occurrence found.")
    }

    private fun alarmPendingIntent(context: Context, alarmId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            alarmId.toInt(),
            Intent(context, AlarmReceiver::class.java)
                .setAction(MainActivity.ACTION_START_ALARM)
                .setData(Uri.parse("bearsnore://alarm/$alarmId"))
                .putExtra(EXTRA_ALARM_ID, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    const val EXTRA_ALARM_ID = "com.bearsnore.extra.ALARM_ID"
    private const val LEGACY_ALARM_REQUEST = 1001
}
