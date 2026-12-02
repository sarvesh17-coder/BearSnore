package com.bearsnore

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MainActivity.ACTION_START_ALARM) return

        val serviceIntent = Intent(context, AlarmService::class.java)
            .setAction(MainActivity.ACTION_START_ALARM)
        context.startForegroundService(serviceIntent)
        context.getSharedPreferences(MainActivity.PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(MainActivity.KEY_ALARM_TIME)
            .apply()
    }
}
