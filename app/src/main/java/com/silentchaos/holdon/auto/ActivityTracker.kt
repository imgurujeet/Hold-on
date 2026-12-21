package com.silentchaos.holdon.auto

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity

/**
 * Google Play Services Activity Recognition, Transition API.
 *
 * Play Services fuses the phone's low-power sensors itself and only wakes us
 * when the activity *changes* (e.g. STILL → IN_VEHICLE), so it costs
 * almost no battery compared to running our own motion classifier.
 */
object ActivityTracker {

    private const val TAG = "ActivityTracker"
    private const val REQUEST_CODE = 4401
    const val ACTION_TRANSITION = "com.silentchaos.holdon.action.ACTIVITY_TRANSITION"

    private val TRACKED = listOf(
        DetectedActivity.IN_VEHICLE,
        DetectedActivity.ON_BICYCLE,
        DetectedActivity.WALKING,
        DetectedActivity.RUNNING,
        DetectedActivity.STILL
    )

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACTIVITY_RECOGNITION
                ) == PackageManager.PERMISSION_GRANTED

    fun register(context: Context) {
        if (!hasPermission(context)) return
        val request = ActivityTransitionRequest(
            TRACKED.map {
                ActivityTransition.Builder()
                    .setActivityType(it)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                    .build()
            }
        )
        try {
            ActivityRecognition.getClient(context)
                .requestActivityTransitionUpdates(request, pendingIntent(context))
                .addOnFailureListener { Log.w(TAG, "Register failed", it) }
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing permission", e)
        }
    }

    fun unregister(context: Context) {
        try {
            ActivityRecognition.getClient(context)
                .removeActivityTransitionUpdates(pendingIntent(context))
        } catch (e: SecurityException) {
            Log.w(TAG, "Unregister failed", e)
        }
    }

    /** Latest ENTER transition in a delivered intent, if any. */
    fun parse(intent: Intent): MotionState? {
        if (!ActivityTransitionResult.hasResult(intent)) return null
        val event = ActivityTransitionResult.extractResult(intent)
            ?.transitionEvents
            ?.lastOrNull { it.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER }
            ?: return null
        return when (event.activityType) {
            DetectedActivity.IN_VEHICLE -> MotionState.IN_VEHICLE
            DetectedActivity.ON_BICYCLE -> MotionState.ON_BICYCLE
            DetectedActivity.WALKING -> MotionState.WALKING
            DetectedActivity.RUNNING -> MotionState.RUNNING
            DetectedActivity.STILL -> MotionState.STILL
            else -> MotionState.UNKNOWN
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        // Must be MUTABLE: Play Services fills the result into the intent's extras.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, AutoProtectionReceiver::class.java).setAction(ACTION_TRANSITION),
            flags
        )
    }
}
