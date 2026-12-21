package com.silentchaos.holdon.detection

import android.app.KeyguardManager
import android.content.Context
import android.hardware.*
import android.widget.Toast
import kotlin.math.sqrt

data class PickPocketConfig(
    val motionThreshold: Float,
    val verificationDelay: Long
)

class PickPocketDetection(
    private val context: Context,
    private val config: PickPocketConfig,
    private val onSuspiciousMovement: () -> Unit
) : SensorEventListener {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val linearAccel: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)

    private val rawAccel: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val accelerometer: Sensor? = linearAccel ?: rawAccel

    private val proximity: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    private var wasCovered = false
    private var uncoverTime = 0L
    private var isRunning = false

    private var motionStartTime = 0L
    private var motionActive = false

    // Gravity estimate for the raw-accelerometer fallback
    private val gravity = FloatArray(3)
    private var gravityInitialized = false
    private var warmupSamples = 0

    private companion object {
        const val GRAVITY_ALPHA = 0.8f
        const val GRAVITY_WARMUP_SAMPLES = 25
    }

    val hasAccelerometer: Boolean
        get() = accelerometer != null

    val hasProximity: Boolean
        get() = proximity != null

    fun start() {

        if (!hasAccelerometer) {
            // Cannot detect without motion sensor

            Toast.makeText(
                context,
                "Your device does not support motion detection (accelerometer missing)",
                Toast.LENGTH_LONG
            ).show()

            return
        }

        if (isRunning) return
        isRunning = true

        gravityInitialized = false
        warmupSamples = 0

        accelerometer?.let {
            sensorManager.registerListener(
                this,
                it,
                SensorManager.SENSOR_DELAY_GAME
            )
        }

        proximity?.let {
            sensorManager.registerListener(
                this,
                it,
                SensorManager.SENSOR_DELAY_NORMAL
            )
        }
    }

    fun stop() {
        if (!isRunning) return
        sensorManager.unregisterListener(this)
        isRunning = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return

        when (event.sensor.type) {

            Sensor.TYPE_PROXIMITY -> {

                if (!hasProximity) return

                val distance = event.values[0]
                val maxRange = proximity?.maximumRange ?: 5f

                val covered = distance < maxRange

                if (wasCovered && !covered) {
                    // Covered → Uncovered transition
                    uncoverTime = System.currentTimeMillis()
                }

                wasCovered = covered
            }

            Sensor.TYPE_LINEAR_ACCELERATION -> {
                handleMotion(event.values[0], event.values[1], event.values[2])
            }

            // Fallback for devices without a linear-acceleration sensor:
            // raw accelerometer includes gravity (~9.8 m/s²), so strip it with
            // a low-pass filter before using the same motion logic.
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]

                if (!gravityInitialized) {
                    gravity[0] = x; gravity[1] = y; gravity[2] = z
                    gravityInitialized = true
                    return
                }

                gravity[0] = GRAVITY_ALPHA * gravity[0] + (1 - GRAVITY_ALPHA) * x
                gravity[1] = GRAVITY_ALPHA * gravity[1] + (1 - GRAVITY_ALPHA) * y
                gravity[2] = GRAVITY_ALPHA * gravity[2] + (1 - GRAVITY_ALPHA) * z

                // Let the filter settle before reporting motion
                if (warmupSamples < GRAVITY_WARMUP_SAMPLES) {
                    warmupSamples++
                    return
                }

                handleMotion(x - gravity[0], y - gravity[1], z - gravity[2])
            }
        }
    }

    private fun handleMotion(x: Float, y: Float, z: Float) {

        val movement = sqrt(x * x + y * y + z * z)
        val now = System.currentTimeMillis()

        // Smart fallback logic
        val effectiveThreshold =
            if (hasProximity)
                config.motionThreshold
            else
                config.motionThreshold * 1.4f // Increase if no proximity

        val withinWindow =
            if (hasProximity)
                now - uncoverTime < config.verificationDelay
            else
                true // No proximity → rely only on motion

        if (movement > effectiveThreshold && withinWindow) {

            if (!motionActive) {
                motionActive = true
                motionStartTime = now
            }

            val sustained = now - motionStartTime > 200 // 200ms sustained motion

            if (sustained) {

                val keyguard =
                    context.getSystemService(Context.KEYGUARD_SERVICE)
                            as KeyguardManager

                if (keyguard.isDeviceLocked) {
                    onSuspiciousMovement()
                }

                motionActive = false
            }

        } else {
            motionActive = false
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}