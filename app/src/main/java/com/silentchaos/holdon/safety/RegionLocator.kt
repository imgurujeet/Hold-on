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

    /**
     * Where a fix resolves to.
     *
     * The country comes back with the region because the two have to be
     * checked against each other. A phone on an Indian network showed
     * "you're in Dhaka Division" on a real device: a last-known fix can be
     * hours old, or land across a border a few kilometres away, and a heading
     * that names another country's region beside this country's numbers is
     * worse than no heading at all.
     */
    data class Place(val region: String?, val countryCode: String?)

    /** The region and its country, or nulls. Never throws. */
    suspend fun placeFor(context: Context, latitude: Double, longitude: Double): Place {
        if (!Geocoder.isPresent()) return Place(null, null)

        return try {
            val geocoder = Geocoder(context, Locale.getDefault())

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { continuation ->
                    geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                        val found = addresses.firstOrNull()
                        continuation.resume(Place(found?.adminArea, found?.countryCode))
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val found = geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                Place(found?.adminArea, found?.countryCode)
            }
        } catch (e: Exception) {
            // No network is the usual reason, and it is not worth a word to
            // the user: the screen simply says "National helplines".
            Log.d(TAG, "Could not name the region: ${e.message}")
            Place(null, null)
        }
    }
}
