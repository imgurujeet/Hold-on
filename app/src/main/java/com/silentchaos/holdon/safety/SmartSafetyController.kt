package com.silentchaos.holdon.safety

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.silentchaos.holdon.engine.SecurityEngine

/**
 * The single entry point for turning Smart Safety on and off.
 *
 * Everything that can change the master state — the dashboard, a reboot, and
 * (in Phase 10) the Quick Settings tile — goes through here, so there is exactly
 * one place that decides whether monitoring may actually run. The tile will not
 * contain any logic of its own.
 */
object SmartSafetyController {

    private const val TAG = "SmartSafety"

    /** What happened when something asked for monitoring. Nothing is silent. */
    enum class Activation {
        /** Monitoring is running. */
        STARTED,

        /** Monitoring is off because the user turned Smart Safety off. */
        STOPPED,

        /** Smart Safety is on, but Android won't let us watch without location. */
        NEEDS_LOCATION_PERMISSION,

        /** Smart Safety is on, but the system refused the foreground service. */
        BLOCKED_BY_SYSTEM
    }

    // ------------------------------------------------------------------
    // Master switch
    // ------------------------------------------------------------------

    suspend fun setEnabled(context: Context, enabled: Boolean): Activation {
        val app = context.applicationContext
        SafetyRepository(app).update { it.copy(masterEnabled = enabled) }
        return sync(app)
    }

    /**
     * Make the running state match the stored settings. Safe to call often —
     * app launch, returning from the permission dialog, after a reboot.
     */
    suspend fun sync(context: Context): Activation {
        val app = context.applicationContext
        val settings = SafetyRepository(app).current()

        if (!settings.masterEnabled) {
            send(app, SafetyMonitorService.ACTION_STOP)
            return Activation.STOPPED
        }

        if (!hasLocationPermission(app)) {
            // Starting a location-typed foreground service without the
            // permission throws SecurityException, so don't even try.
            send(app, SafetyMonitorService.ACTION_STOP)
            return Activation.NEEDS_LOCATION_PERMISSION
        }

        return if (send(app, SafetyMonitorService.ACTION_START)) {
            SafetyRepository(app).markActivity()
            Activation.STARTED
        } else {
            Activation.BLOCKED_BY_SYSTEM
        }
    }

    // ------------------------------------------------------------------
    // Permissions
    // ------------------------------------------------------------------

    fun hasLocationPermission(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_COARSE_LOCATION) ||
                granted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasPreciseLocation(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasBackgroundLocation(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            // Before Android 10 foreground location implied background location.
            hasLocationPermission(context)
        }

    /**
     * Foreground location to ask for first. Android requires background location
     * to be requested *separately*, after foreground has been granted — asking
     * for both at once gets the whole request denied.
     */
    fun foregroundLocationPermissions(): Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    // ------------------------------------------------------------------
    // Service plumbing
    // ------------------------------------------------------------------

    private fun send(context: Context, action: String): Boolean {
        val intent = Intent(context, SafetyMonitorService::class.java).setAction(action)
        return try {
            if (action == SafetyMonitorService.ACTION_START) {
                ContextCompat.startForegroundService(context, intent)
            } else if (SafetyMonitorService.isRunning.value) {
                context.startService(intent)
            }
            true
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Could not $action the safety monitor", e)
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "Not permitted to $action the safety monitor", e)
            false
        }
    }

    /**
     * Smart Safety and the anti-theft engine are independent by design: turning
     * Smart Safety off must never disarm charger or pickpocket protection, and
     * vice versa. Exposed so screens can say what *is* running without guessing.
     */
    fun antiTheftRunning(): Boolean = SecurityEngine.isRunning.value
}
