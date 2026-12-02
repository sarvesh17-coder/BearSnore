package com.bearsnore

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

class MainActivity : Activity() {
    private lateinit var alarmStatus: TextView
    private val preferences by lazy { getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(17, 24, 39)
        window.navigationBarColor = Color.rgb(17, 24, 39)
        buildScreen()
        requestNotificationPermissionIfNeeded()
        refreshAlarmStatus()
    }

    override fun onResume() {
        super.onResume()
        if (::alarmStatus.isInitialized) refreshAlarmStatus()
    }

    private fun buildScreen() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(28), dp(24), dp(28))
            setBackgroundColor(Color.rgb(17, 24, 39))
        }

        page.addView(text(getString(R.string.bear_mascot), 52f, Color.WHITE).apply {
            gravity = Gravity.CENTER
        }, fullWidth())
        page.addView(text(getString(R.string.app_name), 34f, Color.WHITE, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        }, fullWidth())
        page.addView(text(getString(R.string.tagline), 16f, 0xFFB8C2D3.toInt()).apply {
            gravity = Gravity.CENTER
        }, fullWidth())

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(24), dp(22), dp(24))
            background = roundedBackground(0xFF1F2937.toInt(), 22)
        }
        alarmStatus = text(getString(R.string.no_alarm_set), 21f, Color.WHITE, bold = true).apply {
            gravity = Gravity.CENTER
        }
        card.addView(alarmStatus, fullWidth())
        card.addView(text(getString(R.string.alarm_instructions), 15f, 0xFFB8C2D3.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        }, fullWidth())

        page.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(36)
            bottomMargin = dp(26)
        })

        page.addView(actionButton(getString(R.string.set_alarm), 0xFFF5A623.toInt(), Color.rgb(17, 24, 39)) {
            openTimePicker()
        }, fullWidth().apply { bottomMargin = dp(12) })
        page.addView(actionButton(getString(R.string.cancel_alarm), 0xFF374151.toInt(), Color.WHITE) {
            cancelAlarm()
        }, fullWidth())

        page.addView(text(getString(R.string.phone_reminder), 13f, 0xFF8995A8.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(28), 0, 0)
        }, fullWidth())

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(page)
        })
    }

    private fun openTimePicker() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, R.string.allow_notifications, Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
            return
        }

        val alarmManager = getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            Toast.makeText(this, R.string.allow_exact_alarms, Toast.LENGTH_LONG).show()
            val settingsIntent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:$packageName")
            )
            startActivity(settingsIntent)
            return
        }

        val now = Calendar.getInstance()
        TimePickerDialog(
            this,
            { _, hour, minute -> scheduleAlarm(hour, minute) },
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE),
            android.text.format.DateFormat.is24HourFormat(this)
        ).show()
    }

    private fun scheduleAlarm(hour: Int, minute: Int) {
        val now = Calendar.getInstance()
        val alarmTime = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_YEAR, 1)
        }

        val alarmManager = getSystemService(AlarmManager::class.java)
        val showIntent = PendingIntent.getActivity(
            this,
            SHOW_ALARM_REQUEST,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAlarmClock(
            AlarmManager.AlarmClockInfo(alarmTime.timeInMillis, showIntent),
            alarmPendingIntent()
        )
        preferences.edit().putLong(KEY_ALARM_TIME, alarmTime.timeInMillis).apply()
        refreshAlarmStatus()
        Toast.makeText(this, R.string.alarm_set, Toast.LENGTH_SHORT).show()
    }

    private fun cancelAlarm() {
        getSystemService(AlarmManager::class.java).cancel(alarmPendingIntent())
        preferences.edit().remove(KEY_ALARM_TIME).apply()
        refreshAlarmStatus()
        Toast.makeText(this, R.string.alarm_cancelled, Toast.LENGTH_SHORT).show()
    }

    private fun alarmPendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        this,
        ALARM_REQUEST,
        Intent(this, AlarmReceiver::class.java).setAction(ACTION_START_ALARM),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun refreshAlarmStatus() {
        val time = preferences.getLong(KEY_ALARM_TIME, 0L)
        alarmStatus.text = if (time > 0L) {
            getString(
                R.string.alarm_set_for,
                DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(time))
            )
        } else {
            getString(R.string.no_alarm_set)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST)
        }
    }

    private fun text(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun actionButton(label: String, backgroundColor: Int, textColor: Int, onClick: () -> Unit) =
        Button(this).apply {
            text = label
            textSize = 17f
            setTextColor(textColor)
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBackground(backgroundColor, 14)
            minHeight = dp(58)
            setOnClickListener { onClick() }
        }

    private fun roundedBackground(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun fullWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val ACTION_START_ALARM = "com.bearsnore.action.START_ALARM"
        const val ACTION_STOP_ALARM = "com.bearsnore.action.STOP_ALARM"
        const val KEY_ALARM_TIME = "alarm_time"
        const val PREFERENCES_NAME = "bearsnore_settings"
        private const val ALARM_REQUEST = 1001
        private const val SHOW_ALARM_REQUEST = 1002
        private const val NOTIFICATION_PERMISSION_REQUEST = 1003
    }
}
