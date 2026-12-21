package com.silentchaos.holdon.safety

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log

/**
 * Reads the name of the Wi-Fi network the phone is on, and nothing else.
 *
 * This is the cheapest and most certain "you are home" signal there is. GPS
 * indoors is stale, slow or absent, and a phone charging on a bedside table
 * reports whatever fix it had when it last saw the sky — which is how an app
 * like this ends up asking someone asleep in their own bed whether they are
 * all right. The Wi-Fi name costs no battery, works through walls, and is
 * already known to the system.
 *
 * Nothing is scanned: this reads the current connection only, never the list
 * of networks nearby, which is a far more revealing thing to hold.
 */
object SafetyWifi {

    private const val TAG = "SafetyWifi"

    /** Android's placeholder when it will not tell you the name. */
    private const val UNKNOWN = "<unknown ssid>"

    /**
     * The current network name, or empty when there isn't one.
     *
     * Android hides this unless the app holds location permission *and*
     * location services are on, so an empty answer means "can't tell", never
     * "not connected". Every caller treats it as the absence of a signal
     * rather than as evidence of being away.
     */
    fun currentSsid(context: Context): String = try {
        val manager = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? WifiManager

        @Suppress("DEPRECATION") // the replacement needs a privileged permission
        val raw = manager?.connectionInfo?.ssid.orEmpty()

        raw.trim('"')
            .takeIf { it.isNotBlank() && !it.equals(UNKNOWN, ignoreCase = true) }
            .orEmpty()
    } catch (e: SecurityException) {
        Log.w(TAG, "Not allowed to read the Wi-Fi name", e)
        ""
    }

    /** True when the phone is on the Wi-Fi of one of the saved places. */
    fun onSafeNetwork(context: Context, places: List<SafePlace>): Boolean {
        val current = currentSsid(context)
        if (current.isBlank()) return false
        return places.any { it.wifiSsid.isNotBlank() && it.wifiSsid.equals(current, true) }
    }
}
