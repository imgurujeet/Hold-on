package com.silentchaos.holdon.safety

import android.content.Context
import android.telephony.TelephonyManager
import android.util.Log
import java.util.Locale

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
            context.resources.configuration.locales[0].country.lowercase(Locale.US)
        }.getOrNull().orEmpty()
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
        telephony?.networkCountryIso?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.d(TAG, "No network country: ${e.message}")
        null
    }

    private fun simCountry(telephony: TelephonyManager?): String? = try {
        telephony?.simCountryIso?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.d(TAG, "No SIM country: ${e.message}")
        null
    }
}
