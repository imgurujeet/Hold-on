package com.silentchaos.holdon.safety

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.util.Log
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

/**
 * The one piece of location Smart Safety reads so far: the **last known fix**,
 * for attaching to an alert.
 *
 * This is a single cached read, not tracking — `lastLocation` returns whatever
 * fix other apps have already caused the system to take, and costs no extra GPS
 * work. Continuous location arrives with Route Guardian in Phase 5, where it is
 * actually needed and where its battery cost gets measured.
 */
object SafetyLocation {

    private const val TAG = "SafetyLocation"

    /** A fix older than this is reported with its age, never as "where you are". */
    const val STALE_MS = 10 * 60_000L

    @SuppressLint("MissingPermission") // checked by the caller, and caught below
    suspend fun lastKnown(context: Context): Location? {
        if (!SmartSafetyController.hasLocationPermission(context)) return null
        return try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            suspendCancellableCoroutine { continuation ->
                client.lastLocation
                    .addOnSuccessListener { continuation.resume(it) }
                    .addOnFailureListener {
                        Log.w(TAG, "No last known location", it)
                        continuation.resume(null)
                    }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission revoked", e)
            null
        }
    }

    /**
     * A fix recent enough to decide where someone is **right now**.
     *
     * [lastKnown] is fine for labelling an alert ("last seen at...") but
     * dangerous for a decision: a fix taken at home four hours ago would tell
     * Night Guardian you are still at home all the way across town. So this
     * asks the system for a current one and gives up rather than guess.
     *
     * Balanced power, not high accuracy — this answers "which part of the city"
     * and does not need the GPS chip for that.
     */
    @SuppressLint("MissingPermission") // checked here, and caught below
    suspend fun currentFix(
        context: Context,
        maxAgeMs: Long = STALE_MS,
        now: Long = System.currentTimeMillis()
    ): Location? {
        if (!SmartSafetyController.hasLocationPermission(context)) return null

        val cached = lastKnown(context)
        if (cached != null && now - cached.time <= maxAgeMs) return cached

        return try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            suspendCancellableCoroutine { continuation ->
                val cancellation = CancellationTokenSource()
                continuation.invokeOnCancellation { cancellation.cancel() }
                client.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    cancellation.token
                )
                    .addOnSuccessListener { continuation.resume(it) }
                    .addOnFailureListener {
                        Log.w(TAG, "No current location", it)
                        continuation.resume(null)
                    }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission revoked", e)
            null
        }
    }

    /** "28.613900, 77.209000" — coordinates, because a street name needs geocoding. */
    fun describe(location: Location?, now: Long = System.currentTimeMillis()): String {
        if (location == null) return ""
        val coords = String.format(
            Locale.US, "%.6f, %.6f", location.latitude, location.longitude
        )
        val age = now - location.time
        return if (age > STALE_MS) "$coords (last seen ${age / 60_000L} min earlier)" else coords
    }

    /** A plain maps URL: no API key, no billing, opens in whatever map app they have. */
    fun mapsLink(location: Location?): String =
        location?.let {
            String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", it.latitude, it.longitude)
        } ?: ""

    fun formatTime(millis: Long): String =
        SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(millis))
}
