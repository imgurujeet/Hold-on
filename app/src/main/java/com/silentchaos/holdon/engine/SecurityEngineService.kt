package com.silentchaos.holdon.engine

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.silentchaos.holdon.alert.AlertAudioManager
import com.silentchaos.holdon.alert.AlertController
import com.silentchaos.holdon.alert.AlertNotificationManager
import com.silentchaos.holdon.data.preferences.AppPreferencesImpl
import com.silentchaos.holdon.detection.ChargerDetection
import com.silentchaos.holdon.detection.PickPocketConfig
import com.silentchaos.holdon.detection.PickPocketDetection
import com.silentchaos.holdon.auto.AutoRepository
import com.silentchaos.holdon.schedule.ScheduleRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class SecurityEngineService : Service() {

    companion object {
        private const val CHANNEL_ID = "security_engine_channel"
        private const val NOTIFICATION_ID = 1

        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"

        const val EXTRA_MODE = "EXTRA_MODE"
        const val MODE_CHARGER = "MODE_CHARGER"
        const val MODE_PICKPOCKET = "MODE_PICKPOCKET"

        /** Who started protection: the user (default) or a schedule. */
        const val EXTRA_SOURCE = "EXTRA_SOURCE"
        const val SOURCE_USER = "SOURCE_USER"
        const val SOURCE_SCHEDULE = "SOURCE_SCHEDULE"
        const val SOURCE_AUTO = "SOURCE_AUTO"

        /** Why ACTION_STOP was sent. Anything but AUTO counts as the user. */
        const val EXTRA_STOP_REASON = "EXTRA_STOP_REASON"
        const val STOP_REASON_AUTO = "STOP_REASON_AUTO"

        /** Optional sensitivity override for this session (used by schedules). */
        const val EXTRA_THRESHOLD = "EXTRA_THRESHOLD"
        const val EXTRA_DELAY = "EXTRA_DELAY"

        // Remembers the running session so a START_STICKY restart resumes the
        // right mode instead of silently falling back to charger mode.
        private const val SESSION_PREFS = "engine_session"
        private const val KEY_MODE = "mode"
        private const val KEY_SOURCE = "source"
        private const val KEY_THRESHOLD = "threshold"
        private const val KEY_DELAY = "delay"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var scheduleRepository: ScheduleRepository
    private lateinit var autoRepository: AutoRepository

    private var currentSource: String = SOURCE_USER
    private var thresholdOverride: Float? = null
    private var delayOverride: Long? = null

    private lateinit var chargerDetection: ChargerDetection
    private var pickPocketDetection: PickPocketDetection? = null
    private lateinit var alertController: AlertController
    private lateinit var preferences: AppPreferencesImpl

    private var isEngineRunning = false
    private var currentMode: String = MODE_CHARGER

    override fun onCreate() {
        super.onCreate()

        preferences = AppPreferencesImpl(applicationContext)
        scheduleRepository = ScheduleRepository(applicationContext)
        autoRepository = AutoRepository(applicationContext)

        val audioManager = AlertAudioManager(this)
        val notificationManager = AlertNotificationManager(this)

        alertController = AlertController(
            audioManager = audioManager,
            notificationManager = notificationManager,
            preferences = preferences
        )

        SecurityEngine.initialize(alertController)

        chargerDetection = ChargerDetection(
            context = this,
            onChargerRemoved = { SecurityEngine.onChargerRemoved() },
            onChargerConnected = { SecurityEngine.onChargerConnected() }
        )
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        when (intent?.action) {

            ACTION_START -> {
                if (!isEngineRunning) {
                    currentMode = intent.getStringExtra(EXTRA_MODE) ?: MODE_CHARGER
                    currentSource = intent.getStringExtra(EXTRA_SOURCE) ?: SOURCE_USER
                    thresholdOverride = intent.getFloatExtra(EXTRA_THRESHOLD, -1f)
                        .takeIf { it > 0f }
                    delayOverride = intent.getLongExtra(EXTRA_DELAY, -1L)
                        .takeIf { it > 0L }
                }
                startEngine()
            }

            ACTION_STOP -> {
                val byUser = intent.getStringExtra(EXTRA_STOP_REASON) != STOP_REASON_AUTO
                stopEngine(stoppedByUser = byUser)
                stopSelf()
            }

            null -> {
                // Restarted by the system after being killed
                if (!restoreSession()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startEngine()
            }
        }

        return START_STICKY
    }

    private fun startEngine() {

        if (isEngineRunning) return
        isEngineRunning = true

        startForeground(
            NOTIFICATION_ID,
            createForegroundNotification()
        )

        when (currentMode) {

            MODE_CHARGER -> {
                chargerDetection.start()
                SecurityEngine.startMonitoring()
            }

            MODE_PICKPOCKET -> {

                if (isDeviceCharging()) {
                    // Nothing to monitor while plugged in. Leave no half-started
                    // service behind: drop the notification *and* stop.
                    isEngineRunning = false
                    SecurityEngine.onServiceRunning(false)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return
                }

                // Read latest config from DataStore; a schedule may override it
                val config = runBlocking {
                    PickPocketConfig(
                        motionThreshold = thresholdOverride
                            ?: preferences.motionThreshold.first(),
                        verificationDelay = delayOverride
                            ?: preferences.verificationDelay.first()
                    )
                }

                SecurityEngine.updatePickPocketVerificationDelay(config.verificationDelay)
                pickPocketDetection = PickPocketDetection(
                    context = this,
                    config = config,
                    onSuspiciousMovement = {
                        SecurityEngine.onPickPocketDetected()
                    }
                )

                // Disable feature if no accelerometer
                if (pickPocketDetection?.hasAccelerometer == false) {
                    isEngineRunning = false
                    SecurityEngine.onServiceRunning(false)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return
                }

                SecurityEngine.startMonitoring()
                pickPocketDetection?.start()
            }
        }

        SecurityEngine.onServiceRunning(true)
        saveSession()
        val fromSchedule = currentSource == SOURCE_SCHEDULE
        val fromAuto = currentSource == SOURCE_AUTO
        serviceScope.launch {
            // Armed by hand while auto mode was watching: a signal auto mode
            // may be holding back too much (learning is opt-out in settings).
            if (!fromAuto && !fromSchedule && currentMode == MODE_PICKPOCKET) {
                autoRepository.onManualStart()
            }
            scheduleRepository.setSessionActive(fromSchedule)
            autoRepository.setSessionActive(fromAuto)
        }
    }

    private fun stopEngine(stoppedByUser: Boolean = true) {

        if (!isEngineRunning) return
        isEngineRunning = false
        SecurityEngine.onServiceRunning(false)

        chargerDetection.stop()
        pickPocketDetection?.stop()

        SecurityEngine.stopMonitoring()

        clearSession()
        val wasAuto = currentSource == SOURCE_AUTO
        serviceScope.launch {
            scheduleRepository.setSessionActive(false)
            // User disarmed an auto session: respect it and back off for a while
            if (wasAuto && stoppedByUser) autoRepository.snoozeAfterManualStop()
            else autoRepository.setSessionActive(false)
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun saveSession() {
        getSharedPreferences(SESSION_PREFS, MODE_PRIVATE).edit().apply {
            putString(KEY_MODE, currentMode)
            putString(KEY_SOURCE, currentSource)
            putFloat(KEY_THRESHOLD, thresholdOverride ?: -1f)
            putLong(KEY_DELAY, delayOverride ?: -1L)
        }.apply()
    }

    private fun restoreSession(): Boolean {
        val prefs = getSharedPreferences(SESSION_PREFS, MODE_PRIVATE)
        val mode = prefs.getString(KEY_MODE, null) ?: return false
        currentMode = mode
        currentSource = prefs.getString(KEY_SOURCE, SOURCE_USER) ?: SOURCE_USER
        thresholdOverride = prefs.getFloat(KEY_THRESHOLD, -1f).takeIf { it > 0f }
        delayOverride = prefs.getLong(KEY_DELAY, -1L).takeIf { it > 0L }
        return true
    }

    private fun clearSession() {
        getSharedPreferences(SESSION_PREFS, MODE_PRIVATE).edit().clear().apply()
    }

    override fun onDestroy() {

        if (isEngineRunning) {
            chargerDetection.stop()
            pickPocketDetection?.stop()
            SecurityEngine.stopMonitoring()
        }
        SecurityEngine.onServiceRunning(false)
        // serviceScope is intentionally not cancelled: the short DataStore
        // write launched by stopEngine() must finish after stopSelf().

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createForegroundNotification(): Notification {

        val manager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Security Monitoring",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }

        val text = if (currentMode == MODE_PICKPOCKET && currentSource == SOURCE_AUTO)
            "Auto protection: busy place detected"
        else if (currentMode == MODE_PICKPOCKET && currentSource == SOURCE_SCHEDULE)
            "Scheduled pickpocket protection is on"
        else if (currentMode == MODE_PICKPOCKET)
            "Monitoring pickpocket protection"
        else
            "Monitoring charger status"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("HoldOn Active")
            .setContentText(text)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun isDeviceCharging(): Boolean {

        val batteryStatus = registerReceiver(
            null,
            android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )

        val status = batteryStatus?.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            -1
        )

        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
    }
}