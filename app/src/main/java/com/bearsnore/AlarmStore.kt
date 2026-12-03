package com.bearsnore

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object AlarmStore {
    const val PREFERENCES_NAME = "bearsnore_settings"
    const val LEGACY_ALARM_TIME_KEY = "alarm_time"
    private const val ALARMS_KEY = "alarms_v2"

    fun load(context: Context): List<WakeAlarm> {
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val serialized = preferences.getString(ALARMS_KEY, null)
        if (serialized != null) return decode(serialized)

        val legacyTime = preferences.getLong(LEGACY_ALARM_TIME_KEY, 0L)
        val migratedAlarms = if (legacyTime > 0L) {
            val calendar = Calendar.getInstance().apply { timeInMillis = legacyTime }
            listOf(
                WakeAlarm(
                    id = legacyTime,
                    label = "Wake up",
                    hour = calendar.get(Calendar.HOUR_OF_DAY),
                    minute = calendar.get(Calendar.MINUTE),
                    repeatDays = emptySet(),
                    enabled = legacyTime > System.currentTimeMillis()
                )
            )
        } else {
            emptyList()
        }
        save(context, migratedAlarms)
        return migratedAlarms
    }

    fun save(context: Context, alarms: List<WakeAlarm>) {
        val serialized = JSONArray().apply {
            alarms.forEach { alarm ->
                put(
                    JSONObject()
                        .put("id", alarm.id)
                        .put("label", alarm.label)
                        .put("hour", alarm.hour)
                        .put("minute", alarm.minute)
                        .put("repeatDays", JSONArray().apply {
                            alarm.repeatDays.sorted().forEach(::put)
                        })
                        .put("soundUri", alarm.soundUri)
                        .put("shakeDurationSeconds", alarm.shakeDurationSeconds)
                        .put("enabled", alarm.enabled)
                )
            }
        }.toString()

        val saved = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(ALARMS_KEY, serialized)
            .remove(LEGACY_ALARM_TIME_KEY)
            .commit()
        check(saved) { "Could not save BearSnore alarms." }
    }

    fun newId(alarms: List<WakeAlarm>): Long {
        val afterExisting = (alarms.maxOfOrNull(WakeAlarm::id) ?: 0L) + 1L
        return System.currentTimeMillis().coerceAtLeast(afterExisting)
    }

    private fun decode(serialized: String): List<WakeAlarm> {
        val entries = JSONArray(serialized)
        return List(entries.length()) { index ->
            val entry = entries.getJSONObject(index)
            val days = entry.getJSONArray("repeatDays")
            WakeAlarm(
                id = entry.getLong("id"),
                label = entry.getString("label"),
                hour = entry.getInt("hour"),
                minute = entry.getInt("minute"),
                repeatDays = buildSet {
                    for (dayIndex in 0 until days.length()) add(days.getInt(dayIndex))
                },
                enabled = entry.getBoolean("enabled"),
                soundUri = if (entry.isNull("soundUri")) null else entry.getString("soundUri"),
                shakeDurationSeconds = entry.optInt(
                    "shakeDurationSeconds",
                    WakeAlarm.DEFAULT_SHAKE_DURATION_SECONDS
                ).coerceIn(
                    WakeAlarm.MIN_SHAKE_DURATION_SECONDS,
                    WakeAlarm.MAX_SHAKE_DURATION_SECONDS
                )
            )
        }
    }
}
