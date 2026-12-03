package com.bearsnore

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MainActivity.ACTION_START_ALARM) return

        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, 0L)
        val alarms = AlarmStore.load(context)
        val alarm = alarms.firstOrNull { it.id == alarmId && it.enabled } ?: return
        if (alarm.repeats) {
            AlarmScheduler.schedule(context, alarm)
        } else {
            AlarmStore.save(
                context,
                alarms.map { if (it.id == alarm.id) it.copy(enabled = false) else it }
            )
        }

        val serviceIntent = Intent(context, AlarmService::class.java)
            .setAction(MainActivity.ACTION_START_ALARM)
            .putExtra(AlarmService.EXTRA_ALARM_LABEL, alarm.label)
            .putExtra(AlarmService.EXTRA_ALARM_SOUND_URI, alarm.soundUri)
            .putExtra(AlarmService.EXTRA_SHAKE_DURATION_SECONDS, alarm.shakeDurationSeconds)
        context.startForegroundService(serviceIntent)
    }
}
