package com.silentchaos.holdon.safety

import android.content.Context
import android.location.Geocoder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Which state the phone is in, for the heading on the helpline screen.
 *
 * Nothing depends on the answer. It is there so a traveller can see at a
 * glance that the app knows where they are — and the whole list is shown
 * either way, because filtering helplines by a geocoder's opinion is how
 * somebody who just crossed a state line ends up with the wrong numbers.
 *
 * Needs a network, so it fails often and quietly by design.
 */
object RegionLocator {

    private const val TAG = "RegionLocator"

    /** The state, or null when it cannot be worked out. Never throws. */
    suspend fun stateFor(context: Context, latitude: Double, longitude: Double): String? {
        if (!Geocoder.isPresent()) return null

        return try {
            val geocoder = Geocoder(context, Locale.getDefault())

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { continuation ->
                    geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                        continuation.resume(addresses.firstOrNull()?.adminArea)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()?.adminArea
            }
        } catch (e: Exception) {
            // No network is the usual reason, and it is not worth a word to
            // the user: the screen simply says "National helplines".
            Log.d(TAG, "Could not name the region: ${e.message}")
            null
        }
    }
}
