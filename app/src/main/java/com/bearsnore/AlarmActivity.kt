package com.bearsnore

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import kotlin.math.sqrt

class AlarmActivity : Activity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private lateinit var progressBar: ProgressBar
    private lateinit var instruction: TextView
    private lateinit var progressLabel: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val gravity = FloatArray(3)
    private var shakeStartedAt = 0L
    private var lastShakeAt = 0L
    private var dismissed = false
    private var shakeDurationSeconds = WakeAlarm.DEFAULT_SHAKE_DURATION_SECONDS
    private var dismissAfterMillis = shakeDurationSeconds * 1_000L

    private val progressUpdater = object : Runnable {
        override fun run() {
            if (dismissed) return
            val now = SystemClock.elapsedRealtime()
            if (lastShakeAt != 0L && now - lastShakeAt > SHAKE_GAP_MILLIS) {
                resetProgress()
            } else if (shakeStartedAt != 0L) {
                val elapsed = now - shakeStartedAt
                progressBar.progress = elapsed.coerceAtMost(dismissAfterMillis).toInt()
                val secondsLeft = ((dismissAfterMillis - elapsed + 999) / 1000).coerceAtLeast(0)
                progressLabel.text = getString(R.string.seconds_remaining, secondsLeft)
                if (elapsed >= dismissAfterMillis) dismissAlarm()
            }
            handler.postDelayed(this, UPDATE_INTERVAL_MILLIS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updateShakeDuration(intent)
        volumeControlStream = AudioManager.STREAM_ALARM
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        buildScreen()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        if (sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) == null) {
            instruction.setText(R.string.no_motion_sensor)
        }
        handler.post(progressUpdater)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateShakeDuration(intent)
        dismissed = false
        progressBar.max = dismissAfterMillis.toInt()
        resetProgress()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        if (isVolumeKey(keyCode)) true else super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (isVolumeKey(keyCode)) true else super.onKeyUp(keyCode, event)

    override fun onResume() {
        super.onResume()
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        sensorManager.unregisterListener(this)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(progressUpdater)
        sensorManager.unregisterListener(this)
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (dismissed || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        for (axis in 0..2) {
            gravity[axis] = GRAVITY_FILTER * gravity[axis] +
                (1f - GRAVITY_FILTER) * event.values[axis]
        }
        val x = event.values[0] - gravity[0]
        val y = event.values[1] - gravity[1]
        val z = event.values[2] - gravity[2]
        val acceleration = sqrt(x * x + y * y + z * z)
        val now = SystemClock.elapsedRealtime()

        if (acceleration >= SHAKE_THRESHOLD) {
            if (lastShakeAt == 0L || now - lastShakeAt > SHAKE_GAP_MILLIS) {
                shakeStartedAt = now
                progressBar.progress = 0
                instruction.setText(R.string.keep_shaking)
            }
            lastShakeAt = now
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun buildScreen() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(32), dp(28), dp(32))
            setBackgroundColor(Color.rgb(17, 24, 39))
        }
        page.addView(TextView(this).apply {
            text = getString(R.string.bear_mascot)
            textSize = 64f
            gravity = Gravity.CENTER
        }, fullWidth())
        page.addView(TextView(this).apply {
            text = getString(R.string.wake_up)
            textSize = 34f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(10))
        }, fullWidth())
        instruction = TextView(this).apply {
            text = getString(R.string.shake_to_dismiss)
            textSize = 17f
            setTextColor(0xFFB8C2D3.toInt())
            gravity = Gravity.CENTER
        }
        page.addView(instruction, fullWidth())

        val progressCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(24), dp(22), dp(24))
            background = GradientDrawable().apply {
                setColor(0xFF1F2937.toInt())
                cornerRadius = dp(20).toFloat()
            }
        }
        progressLabel = TextView(this).apply {
            text = getString(R.string.seconds_remaining, shakeDurationSeconds)
            textSize = 42f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFF5A623.toInt())
            gravity = Gravity.CENTER
        }
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = dismissAfterMillis.toInt()
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(0xFFF5A623.toInt())
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0xFF374151.toInt())
        }
        progressCard.addView(progressLabel, fullWidth())
        progressCard.addView(progressBar, fullWidth().apply { topMargin = dp(14) })
        page.addView(progressCard, fullWidth().apply {
            topMargin = dp(34)
            bottomMargin = dp(24)
        })
        page.addView(TextView(this).apply {
            text = getString(R.string.progress_resets)
            textSize = 14f
            setTextColor(0xFF8995A8.toInt())
            gravity = Gravity.CENTER
        }, fullWidth())
        setContentView(page)
    }

    private fun resetProgress() {
        shakeStartedAt = 0L
        lastShakeAt = 0L
        progressBar.progress = 0
        progressLabel.text = getString(R.string.seconds_remaining, shakeDurationSeconds)
        instruction.setText(R.string.shake_to_dismiss)
    }

    private fun updateShakeDuration(intent: Intent?) {
        shakeDurationSeconds = (intent?.getIntExtra(
            AlarmService.EXTRA_SHAKE_DURATION_SECONDS,
            WakeAlarm.DEFAULT_SHAKE_DURATION_SECONDS
        ) ?: WakeAlarm.DEFAULT_SHAKE_DURATION_SECONDS).coerceIn(
            WakeAlarm.MIN_SHAKE_DURATION_SECONDS,
            WakeAlarm.MAX_SHAKE_DURATION_SECONDS
        )
        dismissAfterMillis = shakeDurationSeconds * 1_000L
    }

    private fun isVolumeKey(keyCode: Int) = keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
        keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
        keyCode == KeyEvent.KEYCODE_VOLUME_MUTE

    private fun dismissAlarm() {
        if (dismissed) return
        dismissed = true
        sensorManager.unregisterListener(this)
        stopService(Intent(this, AlarmService::class.java).setAction(MainActivity.ACTION_STOP_ALARM))
        instruction.setText(R.string.alarm_dismissed)
        progressLabel.setText(R.string.done)
        progressBar.progress = dismissAfterMillis.toInt()
    }

    private fun fullWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val SHAKE_GAP_MILLIS = 650L
        private const val UPDATE_INTERVAL_MILLIS = 100L
        private const val SHAKE_THRESHOLD = 2.7f
        private const val GRAVITY_FILTER = 0.8f
    }
}
