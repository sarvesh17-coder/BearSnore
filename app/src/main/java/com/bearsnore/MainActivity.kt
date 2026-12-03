package com.bearsnore

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

class MainActivity : Activity() {
    private lateinit var alarmList: LinearLayout
    private lateinit var alarmCount: TextView
    private lateinit var nextAlarmTime: TextView
    private lateinit var nextAlarmDetail: TextView
    private lateinit var statusBanner: TextView
    private var ringtonePickerCallback: ((Uri?) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = NIGHT
        window.navigationBarColor = NIGHT
        AlarmScheduler.cancelLegacyAlarm(this)
        val alarms = AlarmStore.load(this)
        alarms.filter(WakeAlarm::enabled).forEach { AlarmScheduler.schedule(this, it) }
        buildScreen()
        requestNotificationPermissionIfNeeded()
        renderAlarms()
    }

    override fun onResume() {
        super.onResume()
        if (::alarmList.isInitialized) {
            AlarmStore.load(this).filter(WakeAlarm::enabled).forEach { AlarmScheduler.schedule(this, it) }
            renderAlarms()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != RINGTONE_PICKER_REQUEST) return
        val callback = ringtonePickerCallback
        ringtonePickerCallback = null
        if (resultCode != RESULT_OK) return
        val selectedUri = if (Build.VERSION.SDK_INT >= 33) {
            data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        callback?.invoke(selectedUri)
    }

    private fun buildScreen() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(100))
            setBackgroundColor(NIGHT)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        heading.addView(text(getString(R.string.alarm_screen_title), 34f, WHITE, bold = true), fullWidth())
        heading.addView(text(getString(R.string.app_name), 13f, MUTED), fullWidth())
        header.addView(heading, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        page.addView(header, fullWidth().apply { bottomMargin = dp(24) })

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = roundedBackground(CARD, 20)
        }
        hero.addView(text(getString(R.string.next_wakeup), 12f, AMBER, bold = true), fullWidth())
        nextAlarmTime = text("--:--", 46f, WHITE, bold = true).apply {
            setPadding(0, dp(7), 0, dp(2))
        }
        hero.addView(nextAlarmTime, fullWidth())
        nextAlarmDetail = text(getString(R.string.no_alarms_yet), 14f, SOFT_WHITE)
        hero.addView(nextAlarmDetail, fullWidth())
        page.addView(hero, fullWidth().apply { bottomMargin = dp(28) })

        statusBanner = text("", 13f, WHITE).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = roundedBackground(0xFF332719.toInt(), 14)
            visibility = View.GONE
            setOnClickListener { ensureAlarmPermissions() }
        }
        page.addView(statusBanner, fullWidth().apply { bottomMargin = dp(18) })

        val sectionHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sectionHeader.addView(text(getString(R.string.your_alarms), 22f, WHITE, bold = true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        alarmCount = text(getString(R.string.alarm_count, 0), 12f, AMBER, bold = true).apply {
            background = roundedBackground(0xFF292A2D.toInt(), 14)
            setPadding(dp(11), dp(6), dp(11), dp(6))
        }
        sectionHeader.addView(alarmCount)
        page.addView(sectionHeader, fullWidth().apply { bottomMargin = dp(14) })

        alarmList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(alarmList, fullWidth())

        page.addView(text(getString(R.string.shake_reminder), 13f, MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(24), dp(10), 0)
        }, fullWidth())

        val frame = FrameLayout(this)
        frame.addView(ScrollView(this).apply {
            isFillViewport = true
            addView(page)
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        frame.addView(text("+", 32f, NIGHT, bold = true).apply {
            gravity = Gravity.CENTER
            contentDescription = getString(R.string.add_alarm)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(AMBER)
            }
            elevation = dp(8).toFloat()
            setOnClickListener {
                if (ensureAlarmPermissions()) showAlarmEditor()
            }
        }, FrameLayout.LayoutParams(dp(58), dp(58), Gravity.BOTTOM or Gravity.END).apply {
            marginEnd = dp(22)
            bottomMargin = dp(22)
        })
        setContentView(frame)
    }

    private fun renderAlarms() {
        val alarms = AlarmStore.load(this).sortedWith(compareBy({ it.hour }, { it.minute }, { it.id }))
        alarmCount.text = getString(R.string.alarm_count, alarms.size)
        alarmList.removeAllViews()
        if (alarms.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(24), dp(20), dp(24))
                background = roundedBackground(CARD, 20)
            }
            empty.addView(text(getString(R.string.empty_alarm_title), 17f, WHITE, bold = true), fullWidth())
            empty.addView(text(getString(R.string.empty_alarm_message), 14f, MUTED).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
            }, fullWidth())
            alarmList.addView(empty, fullWidth())
        } else {
            alarms.forEach { alarm ->
                alarmList.addView(alarmCard(alarm), fullWidth().apply {
                    bottomMargin = dp(12)
                })
            }
        }
        updateNextAlarm(alarms)
        updatePermissionBanner(alarms)
    }

    private fun alarmCard(alarm: WakeAlarm): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(14))
            background = roundedBackground(CARD, 20)
        }
        val mainRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        details.addView(text(
            DateFormat.getTimeInstance(DateFormat.SHORT).format(timeFor(alarm)),
            38f,
            if (alarm.enabled) WHITE else MUTED,
            bold = true
        ), fullWidth())
        details.addView(text(alarm.label, 14f, if (alarm.enabled) SOFT_WHITE else MUTED), fullWidth())
        mainRow.addView(details, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val toggle = Switch(this).apply {
            isChecked = alarm.enabled
            contentDescription = getString(R.string.toggle_alarm, alarm.label)
            thumbTintList = ColorStateList.valueOf(if (alarm.enabled) AMBER else 0xFF9AA4B2.toInt())
            trackTintList = ColorStateList.valueOf(if (alarm.enabled) 0x66F5A623 else 0xFF465164.toInt())
            setOnCheckedChangeListener { _, checked -> setAlarmEnabled(alarm, checked) }
        }
        mainRow.addView(toggle)
        card.addView(mainRow, fullWidth())

        card.addView(text(repeatDescription(alarm), 13f, if (alarm.enabled) AMBER else MUTED).apply {
            setPadding(0, dp(8), 0, dp(10))
        }, fullWidth())
        card.addView(text(
            getString(R.string.shake_timer_summary, alarm.shakeDurationSeconds),
            13f,
            MUTED
        ).apply {
            setPadding(0, 0, 0, dp(10))
        }, fullWidth())

        card.addView(text(
            getString(R.string.sound_summary, alarmSoundName(alarm.soundUri)),
            13f,
            SOFT_WHITE
        ).apply {
            contentDescription = getString(R.string.change_sound_for_alarm, alarm.label)
            background = roundedBackground(0xFF292A2D.toInt(), 12)
            setPadding(dp(11), dp(8), dp(11), dp(8))
            setOnClickListener { changeAlarmSound(alarm) }
        }, fullWidth())

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        actionRow.addView(text(getString(R.string.edit_alarm), 14f, SOFT_WHITE).apply {
            gravity = Gravity.CENTER
            background = roundedBackground(0xFF292A2D.toInt(), 12)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { showAlarmEditor(alarm) }
        })
        actionRow.addView(text(getString(R.string.delete_alarm), 14f, 0xFFFF9A8B.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), 0, dp(8))
            setOnClickListener { confirmDelete(alarm) }
        })
        card.addView(actionRow, fullWidth())
        return card
    }

    private fun showAlarmEditor(existing: WakeAlarm? = null) {
        val alarms = AlarmStore.load(this)
        val now = Calendar.getInstance().apply {
            add(Calendar.MINUTE, 5)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val timePicker = TimePicker(this).apply {
            setIs24HourView(android.text.format.DateFormat.is24HourFormat(this@MainActivity))
            hour = existing?.hour ?: now.get(Calendar.HOUR_OF_DAY)
            minute = existing?.minute ?: now.get(Calendar.MINUTE)
        }
        val labelInput = EditText(this).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            hint = getString(R.string.alarm_label_hint)
            setText(existing?.label ?: "")
        }
        var selectedSoundUri = existing?.soundUri
        val soundSummary = text(
            getString(R.string.sound_summary, alarmSoundName(selectedSoundUri)),
            14f,
            SOFT_WHITE
        )
        val soundSelector = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = roundedBackground(CARD, 14)
            addView(text(getString(R.string.sound_icon), 19f, AMBER, bold = true))
            addView(soundSummary, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10)
            })
            addView(text("›", 24f, MUTED))
            setOnClickListener {
                launchRingtonePicker(selectedSoundUri) { pickedUri ->
                    selectedSoundUri = normalizeSoundUri(pickedUri)
                    soundSummary.text = getString(
                        R.string.sound_summary,
                        alarmSoundName(selectedSoundUri)
                    )
                }
            }
        }
        val selectedDays = existing?.repeatDays?.toMutableSet() ?: mutableSetOf()
        val shakeDurationPicker = NumberPicker(this).apply {
            minValue = WakeAlarm.MIN_SHAKE_DURATION_SECONDS
            maxValue = WakeAlarm.MAX_SHAKE_DURATION_SECONDS
            value = existing?.shakeDurationSeconds ?: WakeAlarm.DEFAULT_SHAKE_DURATION_SECONDS
            displayedValues = (minValue..maxValue).map {
                getString(R.string.shake_duration_option, it)
            }.toTypedArray()
            wrapSelectorWheel = false
            contentDescription = getString(R.string.shake_duration_title)
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(12))
        }
        form.addView(labelInput, fullWidth().apply { bottomMargin = dp(6) })
        form.addView(timePicker, fullWidth())
        form.addView(soundSelector, fullWidth().apply { topMargin = dp(4) })
        form.addView(text(getString(R.string.shake_duration_title), 14f, SOFT_WHITE, bold = true).apply {
            setPadding(0, dp(12), 0, dp(2))
        }, fullWidth())
        val shakeDurationRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(text(getString(R.string.shake_duration_description), 13f, MUTED),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(shakeDurationPicker, LinearLayout.LayoutParams(dp(100), dp(56)))
        }
        form.addView(shakeDurationRow, fullWidth())
        form.addView(text(getString(R.string.repeat_on), 14f, SOFT_WHITE, bold = true).apply {
            setPadding(0, dp(8), 0, dp(8))
        }, fullWidth())

        val daysRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val weekdayLabels = resources.getStringArray(R.array.weekday_short)
        val calendarDays = intArrayOf(
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY,
            Calendar.SATURDAY,
            Calendar.SUNDAY
        )
        val fullWeekdays = java.text.DateFormatSymbols.getInstance().weekdays
        weekdayLabels.forEachIndexed { day, label ->
            val chip = text(label, 12f, SOFT_WHITE, bold = true).apply {
                gravity = Gravity.CENTER
                background = roundedBackground(if (day in selectedDays) AMBER else 0xFF37445A.toInt(), 12)
                setTextColor(if (day in selectedDays) NIGHT else SOFT_WHITE)
                contentDescription = getString(R.string.weekday_toggle, fullWeekdays[calendarDays[day]])
                setPadding(dp(6), dp(10), dp(6), dp(10))
                setOnClickListener {
                    if (!selectedDays.add(day)) selectedDays.remove(day)
                    background = roundedBackground(if (day in selectedDays) AMBER else 0xFF37445A.toInt(), 12)
                    setTextColor(if (day in selectedDays) NIGHT else SOFT_WHITE)
                }
            }
            daysRow.addView(chip, LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                marginEnd = dp(4)
                if (day == 0) marginStart = 0
            })
        }
        form.addView(daysRow, fullWidth())
        form.addView(text(getString(R.string.repeat_hint), 12f, MUTED).apply {
            setPadding(0, dp(8), 0, 0)
        }, fullWidth())

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) R.string.new_alarm else R.string.edit_alarm)
            .setView(ScrollView(this).apply { addView(form) })
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save_alarm, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (!ensureAlarmPermissions()) return@setOnClickListener
                val latestAlarms = AlarmStore.load(this)
                val alarm = WakeAlarm(
                    id = existing?.id ?: AlarmStore.newId(latestAlarms),
                    label = labelInput.text.toString().trim().ifEmpty {
                        getString(R.string.default_alarm_label)
                    },
                    hour = timePicker.hour,
                    minute = timePicker.minute,
                    repeatDays = selectedDays.toSet(),
                    enabled = existing?.enabled ?: true,
                    soundUri = selectedSoundUri,
                    shakeDurationSeconds = shakeDurationPicker.value
                )
                val updatedAlarms = if (existing == null) {
                    latestAlarms + alarm
                } else {
                    latestAlarms.map { if (it.id == existing.id) alarm else it }
                }
                AlarmStore.save(this, updatedAlarms)
                if (alarm.enabled) AlarmScheduler.schedule(this, alarm)
                renderAlarms()
                Toast.makeText(this, R.string.alarm_saved, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun setAlarmEnabled(alarm: WakeAlarm, enabled: Boolean) {
        if (enabled && !ensureAlarmPermissions()) {
            renderAlarms()
            return
        }
        val alarms = AlarmStore.load(this)
        val updated = alarms.map { if (it.id == alarm.id) it.copy(enabled = enabled) else it }
        AlarmStore.save(this, updated)
        if (enabled) {
            AlarmScheduler.schedule(this, alarm.copy(enabled = true))
        } else {
            AlarmScheduler.cancel(this, alarm.id)
        }
        renderAlarms()
    }

    private fun confirmDelete(alarm: WakeAlarm) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_alarm_title)
            .setMessage(getString(R.string.delete_alarm_message, alarm.label))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete_alarm) { _, _ ->
                AlarmScheduler.cancel(this, alarm.id)
                AlarmStore.save(this, AlarmStore.load(this).filterNot { it.id == alarm.id })
                renderAlarms()
            }
            .show()
    }

    private fun changeAlarmSound(alarm: WakeAlarm) {
        launchRingtonePicker(alarm.soundUri) { pickedUri ->
            val updated = alarm.copy(soundUri = normalizeSoundUri(pickedUri))
            val alarms = AlarmStore.load(this).map { if (it.id == alarm.id) updated else it }
            AlarmStore.save(this, alarms)
            renderAlarms()
        }
    }

    private fun launchRingtonePicker(currentSoundUri: String?, onPicked: (Uri?) -> Unit) {
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val existingUri = currentSoundUri?.let(Uri::parse) ?: defaultUri
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.choose_alarm_sound))
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, defaultUri)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
        ringtonePickerCallback = onPicked
        startActivityForResult(intent, RINGTONE_PICKER_REQUEST)
    }

    private fun normalizeSoundUri(uri: Uri?): String? {
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        return if (uri == null || uri == defaultUri) null else uri.toString()
    }

    private fun alarmSoundName(soundUri: String?): String {
        if (soundUri == null) return getString(R.string.default_alarm_sound)
        val ringtone = RingtoneManager.getRingtone(this, Uri.parse(soundUri))
        return ringtone?.getTitle(this) ?: getString(R.string.selected_alarm_sound)
    }

    private fun updateNextAlarm(alarms: List<WakeAlarm>) {
        val next = alarms.asSequence()
            .filter(WakeAlarm::enabled)
            .map { it to AlarmScheduler.nextTriggerTime(it, System.currentTimeMillis()) }
            .minByOrNull { it.second }
        if (next == null) {
            nextAlarmTime.text = "--:--"
            nextAlarmDetail.setText(
                if (alarms.isEmpty()) R.string.no_alarms_yet else R.string.all_alarms_off
            )
        } else {
            val (alarm, triggerAt) = next
            nextAlarmTime.text = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(triggerAt))
            nextAlarmDetail.text = getString(
                R.string.next_alarm_detail,
                alarm.label,
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(triggerAt))
            )
        }
    }

    private fun updatePermissionBanner(alarms: List<WakeAlarm>) {
        val hasEnabledAlarm = alarms.any(WakeAlarm::enabled)
        val message = when {
            Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                R.string.allow_notifications
            hasEnabledAlarm && !AlarmScheduler.canScheduleExactAlarms(this) ->
                R.string.allow_exact_alarms
            else -> null
        }
        if (message == null) {
            statusBanner.visibility = View.GONE
        } else {
            statusBanner.setText(message)
            statusBanner.visibility = View.VISIBLE
        }
    }

    private fun ensureAlarmPermissions(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, R.string.allow_notifications, Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
            return false
        }
        val alarmManager = getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            Toast.makeText(this, R.string.allow_exact_alarms, Toast.LENGTH_LONG).show()
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:$packageName")
                )
            )
            return false
        }
        return true
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST)
        }
    }

    private fun repeatDescription(alarm: WakeAlarm): String {
        if (!alarm.repeats) return getString(R.string.one_time_alarm)
        val calendarDays = intArrayOf(
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY,
            Calendar.SATURDAY,
            Calendar.SUNDAY
        )
        val names = java.text.DateFormatSymbols.getInstance().shortWeekdays
        val days = alarm.repeatDays.sorted().map { names[calendarDays[it]] }.joinToString(" · ")
        return getString(R.string.repeats_on_days, days)
    }

    private fun timeFor(alarm: WakeAlarm): Date = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, alarm.hour)
        set(Calendar.MINUTE, alarm.minute)
    }.time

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
        private const val NOTIFICATION_PERMISSION_REQUEST = 1003
        private const val RINGTONE_PICKER_REQUEST = 1004
        private const val NIGHT = 0xFF101113.toInt()
        private const val CARD = 0xFF1C1C1E.toInt()
        private const val AMBER = 0xFFFF9F0A.toInt()
        private const val WHITE = Color.WHITE
        private const val SOFT_WHITE = 0xFFE5E5E7.toInt()
        private const val MUTED = 0xFF8E8E93.toInt()
    }
}
