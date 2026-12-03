package com.bearsnore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager

class AlarmService : Service() {
    private val soundHandler = Handler(Looper.getMainLooper())
    private var ringtone: Ringtone? = null
    private var toneGenerator: ToneGenerator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var alarmLabel = ""
    private var alarmSoundUri: Uri? = null
    private var shakeDurationSeconds = WakeAlarm.DEFAULT_SHAKE_DURATION_SECONDS
    private var previousAlarmVolume: Int? = null

    private val ringtoneReplay = object : Runnable {
        override fun run() {
            val activeRingtone = ringtone ?: return
            if (!activeRingtone.isPlaying) activeRingtone.play()
            soundHandler.postDelayed(this, SOUND_CHECK_INTERVAL_MILLIS)
        }
    }

    private val volumeEnforcer = object : Runnable {
        override fun run() {
            if (ringtone == null && toneGenerator == null) return
            enforceFullAlarmVolume()
            soundHandler.postDelayed(this, VOLUME_ENFORCEMENT_INTERVAL_MILLIS)
        }
    }

    private val fallbackBeep = object : Runnable {
        override fun run() {
            val activeToneGenerator = toneGenerator ?: return
            activeToneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, FALLBACK_BEEP_DURATION_MILLIS)
            soundHandler.postDelayed(this, FALLBACK_BEEP_INTERVAL_MILLIS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == MainActivity.ACTION_STOP_ALARM) {
            stopAlarm()
            return START_NOT_STICKY
        }

        alarmLabel = intent?.getStringExtra(EXTRA_ALARM_LABEL) ?: alarmLabel
        shakeDurationSeconds = intent?.getIntExtra(
            EXTRA_SHAKE_DURATION_SECONDS,
            shakeDurationSeconds
        )?.coerceIn(
            WakeAlarm.MIN_SHAKE_DURATION_SECONDS,
            WakeAlarm.MAX_SHAKE_DURATION_SECONDS
        ) ?: shakeDurationSeconds
        if (intent?.hasExtra(EXTRA_ALARM_SOUND_URI) == true) {
            val newSoundUri = intent.getStringExtra(EXTRA_ALARM_SOUND_URI)?.let(Uri::parse)
            if (newSoundUri != alarmSoundUri) {
                stopAlarmSound(restoreVolume = false)
                alarmSoundUri = newSoundUri
            }
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        enforceFullAlarmVolume()
        startAlarmSound()
        startVolumeEnforcement()
        holdWakeLock()
        return START_REDELIVER_INTENT
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopAlarmSound()
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        wakeLock = null
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val alarmIntent = PendingIntent.getActivity(
            this,
            ALARM_ACTIVITY_REQUEST,
            Intent(this, AlarmActivity::class.java)
                .putExtra(EXTRA_SHAKE_DURATION_SECONDS, shakeDurationSeconds)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.alarm_notification_title))
            .setContentText(
                getString(
                    R.string.alarm_notification_text,
                    alarmLabel.ifBlank { getString(R.string.default_alarm_label) },
                    shakeDurationSeconds
                )
            )
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setOngoing(true)
            .setFullScreenIntent(alarmIntent, true)
            .setContentIntent(alarmIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.alarm_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.alarm_channel_description)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun startAlarmSound() {
        if (ringtone?.isPlaying == true || toneGenerator != null) return
        val defaultAlarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ringtone = alarmSoundUri?.let { RingtoneManager.getRingtone(this, it) }
            ?: defaultAlarmUri?.let { RingtoneManager.getRingtone(this, it) }
        val activeRingtone = ringtone
        if (activeRingtone != null) {
            activeRingtone.setStreamType(AudioManager.STREAM_ALARM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) activeRingtone.isLooping = true
            activeRingtone.play()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                soundHandler.postDelayed(ringtoneReplay, SOUND_CHECK_INTERVAL_MILLIS)
            }
        } else {
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            soundHandler.post(fallbackBeep)
        }
    }

    private fun startVolumeEnforcement() {
        soundHandler.removeCallbacks(volumeEnforcer)
        soundHandler.post(volumeEnforcer)
    }

    private fun enforceFullAlarmVolume() {
        val audioManager = getSystemService(AudioManager::class.java)
        val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        if (previousAlarmVolume == null) previousAlarmVolume = currentVolume
        val maximumVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        if (currentVolume != maximumVolume) {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maximumVolume, 0)
        }
    }

    private fun holdWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BearSnore:Alarm")
            .apply { acquire(WAKE_LOCK_TIMEOUT_MILLIS) }
    }

    private fun stopAlarm() {
        stopAlarmSound()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopAlarmSound(restoreVolume: Boolean = true) {
        soundHandler.removeCallbacks(ringtoneReplay)
        soundHandler.removeCallbacks(fallbackBeep)
        soundHandler.removeCallbacks(volumeEnforcer)
        ringtone?.stop()
        ringtone = null
        toneGenerator?.stopTone()
        toneGenerator?.release()
        toneGenerator = null
        if (restoreVolume) {
            previousAlarmVolume?.let {
                getSystemService(AudioManager::class.java)
                    .setStreamVolume(AudioManager.STREAM_ALARM, it, 0)
            }
            previousAlarmVolume = null
        }
    }

    companion object {
        private const val CHANNEL_ID = "bearsnore_alarm"
        private const val NOTIFICATION_ID = 1
        private const val ALARM_ACTIVITY_REQUEST = 2001
        const val EXTRA_ALARM_LABEL = "com.bearsnore.extra.ALARM_LABEL"
        const val EXTRA_ALARM_SOUND_URI = "com.bearsnore.extra.ALARM_SOUND_URI"
        const val EXTRA_SHAKE_DURATION_SECONDS = "com.bearsnore.extra.SHAKE_DURATION_SECONDS"
        private const val SOUND_CHECK_INTERVAL_MILLIS = 1_000L
        private const val VOLUME_ENFORCEMENT_INTERVAL_MILLIS = 250L
        private const val FALLBACK_BEEP_DURATION_MILLIS = 900
        private const val FALLBACK_BEEP_INTERVAL_MILLIS = 1_200L
        private const val WAKE_LOCK_TIMEOUT_MILLIS = 30 * 60 * 1_000L
    }
}
