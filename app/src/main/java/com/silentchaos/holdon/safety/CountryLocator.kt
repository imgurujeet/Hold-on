package com.silentchaos.holdon.safety

import android.content.Context
import android.telephony.TelephonyManager
import android.util.Log

/**
 * Which country the phone is in — not which country it is from.
 *
 * The distinction is the whole point of this file. A phone bought in India and
 * carried to Bangkok still has an Indian SIM and an Indian locale, and both
 * would confidently answer "India" while its owner stands in Thailand needing
 * 191. The network the phone is registered on is the only one of the three
 * that moves with the person, so it is asked first.
 *
 * Needs no permission and no connection: the network's country code is already
 * known to the phone the moment it registers.
 */
object CountryLocator {

    private const val TAG = "CountryLocator"

    /** Two hours. Long enough that opening the screen rarely wakes the GPS. */
    private const val FIX_GOOD_ENOUGH_MS = 2 * 60 * 60 * 1000L

    /**
     * ISO 3166-1 alpha-2, lowercase, or empty when nothing can say.
     *
     * In order of how well each source tracks where the person actually is:
     *  1. the network the phone is registered on, which changes when they land;
     *  2. the SIM's home country, right until they travel;
     *  3. the phone's locale, which is really a language preference.
     */
    fun current(context: Context): String {
        val telephony = runCatching {
            context.applicationContext.getSystemService(TelephonyManager::class.java)
        }.getOrNull()

        networkCountry(telephony)?.let { return it }
        simCountry(telephony)?.let { return it }

        return runCatching {
            Helplines.normalise(context.resources.configuration.locales[0].country)
        }.getOrNull().orEmpty()
    }

    /**
     * Where the phone is, worked out from its own position first.
     *
     * [region] is the state or province, and it is only ever filled in when it
     * came from the same fix as [iso] — a region from one source and a country
     * from another produced "Helplines for India · you're in Dhaka Division"
     * on a real device, which is the kind of heading that makes somebody
     * distrust the numbers under it.
     */
    data class Located(
        val iso: String,
        val region: String? = null,
        /** True when a position fix decided it, rather than the SIM or network. */
        val fromPosition: Boolean = false
    )

    /**
     * The country from an actual position where one can be had, falling back
     * to the network.
     *
     * Position wins because it is the literal answer to "which country am I
     * standing in". A SIM says where the phone was sold and a network says
     * where it is registered, which near a border or on a roaming agreement
     * can be the country next door.
     */
    suspend fun locate(context: Context): Located {
        val app = context.applicationContext
        val fromNetwork = current(app)

        // A country is a coarse question, so an old fix answers it perfectly
        // well. Accepting a cached one means the common case -- at home, in
        // the country the SIM already named -- costs no GPS and no battery,
        // and someone who has actually travelled has moved, which produces a
        // fresh fix anyway.
        val fix = runCatching {
            SafetyLocation.currentFix(app, maxAgeMs = FIX_GOOD_ENOUGH_MS)
        }.getOrNull() ?: return Located(fromNetwork)

        val place = runCatching {
            RegionLocator.placeFor(app, fix.latitude, fix.longitude)
        }.getOrNull() ?: return Located(fromNetwork)

        val fromFix = Helplines.normalise(place.countryCode)
        if (fromFix.isBlank()) return Located(fromNetwork)

        return Located(iso = fromFix, region = place.region, fromPosition = true)
    }

    /** True when the SIM's country and the network's country disagree: travelling. */
    fun isAbroad(context: Context): Boolean {
        val telephony = runCatching {
            context.applicationContext.getSystemService(TelephonyManager::class.java)
        }.getOrNull() ?: return false

        val network = networkCountry(telephony) ?: return false
        val sim = simCountry(telephony) ?: return false
        return network != sim
    }

    private fun networkCountry(telephony: TelephonyManager?): String? = try {
        // Helplines.normalise also splits a dual-SIM "in,in" into "in".
        Helplines.normalise(telephony?.networkCountryIso).takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.d(TAG, "No network country: ${e.message}")
        null
    }

    private fun simCountry(telephony: TelephonyManager?): String? = try {
        Helplines.normalise(telephony?.simCountryIso).takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.d(TAG, "No SIM country: ${e.message}")
        null
    }
}
