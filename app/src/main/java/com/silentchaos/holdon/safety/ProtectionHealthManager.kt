package com.silentchaos.holdon.safety

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.silentchaos.holdon.schedule.ScheduleManager

/**
 * Reads the device's real state for [ProtectionHealth].
 *
 * Nothing here decides anything — it only reports what Android says, so the
 * judgement stays in the pure, unit-tested [ProtectionHealth].
 */
object ProtectionHealthManager {

    fun input(
        context: Context,
        settings: SafetySettings,
        lastActivityAt: Long,
        /** Filled in by the contacts repository from Phase 2 onwards. */
        trustedContactCount: Int = 0,
        /** How many safe places are saved, which decides whether Night Guardian can ever fire. */
        safePlaceCount: Int = 0,
        now: Long = System.currentTimeMillis()
    ): HealthInput {
        val app = context.applicationContext
        return HealthInput(
            masterEnabled = settings.masterEnabled,
            setupComplete = settings.setupComplete,
            coarseLocation = SmartSafetyController.hasLocationPermission(app),
            preciseLocation = SmartSafetyController.hasPreciseLocation(app),
            backgroundLocation = SmartSafetyController.hasBackgroundLocation(app),
            locationServicesOn = locationServicesOn(app),
            notifications = notificationsAllowed(app),
            batteryUnrestricted = batteryUnrestricted(app),
            exactAlarmsAllowed = ScheduleManager.canScheduleExactAlarms(app),
            guardianEnabled = settings.guardianEnabled,
            safePlaceCount = safePlaceCount,
            trustedContactCount = trustedContactCount,
            hasMessagingPath = hasTelephony(app),
            monitoringRunning = SafetyMonitorService.isRunning.value,
            lastActivityAt = lastActivityAt,
            now = now
        )
    }

    fun locationServicesOn(context: Context): Boolean {
        val manager = context.getSystemService(LocationManager::class.java) ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    fun notificationsAllowed(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    fun batteryUnrestricted(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return false
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * Whether the phone can send an SMS at all. This says nothing about signal
     * or whether a message was delivered — Smart Safety never claims delivery it
     * hasn't been told about.
     */
    fun hasTelephony(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
}
