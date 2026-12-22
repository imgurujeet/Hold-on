package com.silentchaos.holdon.safety

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fetches emergency numbers for a country HoldOn does not carry, and caches
 * the answer so it survives losing the connection.
 *
 * Uses [HttpURLConnection], which is already in the platform: a helpline
 * lookup is not worth adding an HTTP library for.
 *
 * **What leaves the phone is a two-letter country code and nothing else.** No
 * coordinates, no identity, no device details. The request carries a generic
 * client name because the endpoint asks callers to identify themselves, and
 * that name says "HoldOn", not who is holding it.
 */
object HelplineFetcher {

    private const val TAG = "HelplineFetcher"
    private const val TIMEOUT_MS = 12_000

    /** A generic client name. Never the person, never their phone. */
    private const val CLIENT = "HoldOnSafetyApp/1.0 (emergency helpline lookup)"

    sealed interface Outcome {
        data class Found(val result: HelplineLookup.Result) : Outcome
        /** The country is reachable but the source has nothing for it. */
        data object Nothing : Outcome
        data object Offline : Outcome
        data class Failed(val because: String) : Outcome
    }

    fun isOnline(context: Context): Boolean {
        val manager = runCatching {
            context.applicationContext.getSystemService(ConnectivityManager::class.java)
        }.getOrNull() ?: return false
        val capabilities = runCatching {
            manager.getNetworkCapabilities(manager.activeNetwork)
        }.getOrNull() ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * Cache first, network second.
     *
     * The cached copy is returned even when it is stale: a number from last
     * month beats a spinner, and the screen shows the date it was fetched so
     * the person can judge it themselves.
     */
    suspend fun load(
        context: Context,
        iso: String,
        force: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): Outcome = withContext(Dispatchers.IO) {
        if (iso.isBlank()) return@withContext Outcome.Nothing

        val app = context.applicationContext
        val repository = SafetyRepository(app)
        val cached = repository.helplineLookupFor(iso)

        if (!force && cached != null && !cached.isStale(now)) {
            return@withContext Outcome.Found(cached)
        }

        if (!isOnline(app)) {
            return@withContext cached?.let { Outcome.Found(it) } ?: Outcome.Offline
        }

        val body = request(HelplineLookup.endpointFor(iso))
            ?: return@withContext cached?.let { Outcome.Found(it) }
                ?: Outcome.Failed("Couldn't reach the list")

        val parsed = HelplineLookup.parse(body, iso, now)
            ?: return@withContext cached?.let { Outcome.Found(it) } ?: Outcome.Nothing

        repository.saveHelplineLookup(parsed)
        Outcome.Found(parsed)
    }

    private fun request(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/sparql-results+json")
                setRequestProperty("User-Agent", CLIENT)
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.d(TAG, "Lookup returned ${connection.responseCode}")
                return null
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            Log.d(TAG, "Lookup failed: ${e.message}")
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }
}
