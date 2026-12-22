package com.silentchaos.holdon.safety

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Emergency numbers for a country HoldOn does not carry, looked up online.
 *
 * The source is Wikidata, which is free, needs no key, and publishes
 * machine-readable emergency numbers for most countries. It is also
 * **community-maintained**, which is the whole reason this is a separate layer
 * from the bundled table rather than mixed into it: a number somebody edited
 * last Tuesday cannot be shown with the same confidence as one that was
 * checked against a government source.
 *
 * So everything that comes through here is labelled as looked up, dated, and
 * never replaces the bundled numbers for a country that has them. 112 stays on
 * the screen regardless.
 *
 * The real data is messier than the idea. A sample from five countries came
 * back with the same number listed once per service, numbers with no service
 * at all, and in one case two different "main" numbers that disagree. So this
 * validates, merges and sorts rather than trusting the shape of what arrives.
 */
object HelplineLookup {

    /** Only the two-letter country code leaves the phone. Nothing else. */
    private const val ENDPOINT = "https://query.wikidata.org/sparql"

    /** Plausible emergency numbers are short. Anything else is a parsing mistake. */
    private val VALID = Regex("^[0-9]{2,6}$")

    /** Sanity cap: a screen of twenty numbers helps nobody. */
    const val MAX_LINES = 6

    /** A lookup older than this is worth refreshing when there's a connection. */
    const val STALE_AFTER_MS = 30L * 24 * 60 * 60 * 1000

    @Serializable
    data class Found(
        val number: String,
        /** "Police", "Fire", "Ambulance" — may be empty when the source doesn't say. */
        val services: List<String> = emptyList()
    ) {
        val label: String
            get() = when {
                services.isEmpty() -> "Emergency"
                services.size >= 3 -> "Emergency"
                else -> services.joinToString(" / ")
            }
    }

    @Serializable
    data class Result(
        val iso: String,
        val countryName: String,
        val lines: List<Found>,
        val fetchedAt: Long
    ) {
        val isEmpty: Boolean get() = lines.isEmpty()

        fun isStale(now: Long): Boolean = now - fetchedAt > STALE_AFTER_MS
    }

    /** The query. Asks for the country's name too, so the screen can say it. */
    fun queryFor(iso: String): String = """
        SELECT ?countryLabel ?numberLabel ?serviceLabel WHERE {
          ?country wdt:P297 "${iso.uppercase().take(2)}" .
          ?country p:P2852 ?st .
          ?st ps:P2852 ?number .
          OPTIONAL { ?st pq:P366 ?service . }
          SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
        }
    """.trimIndent()

    fun endpointFor(iso: String): String =
        "$ENDPOINT?format=json&query=" + urlEncode(queryFor(iso))

    /**
     * Turns the response into something showable, or null if nothing survives.
     *
     * Three things happen here, all of them because the real data needs them:
     * numbers that are not short digit strings are dropped; the same number
     * listed once per service becomes one entry with its services collected;
     * and the result is capped and ordered so the screen is readable.
     */
    fun parse(body: String, iso: String, now: Long): Result? {
        val bindings = runCatching {
            Json.parseToJsonElement(body)
                .jsonObject["results"]?.jsonObject
                ?.get("bindings")?.jsonArray
        }.getOrNull() ?: return null

        var countryName = ""
        val services = linkedMapOf<String, MutableSet<String>>()

        bindings.forEach { element ->
            val row = runCatching { element.jsonObject }.getOrNull() ?: return@forEach

            fun value(key: String): String? = runCatching {
                row[key]?.jsonObject?.get("value")?.jsonPrimitive?.content
            }.getOrNull()

            value("countryLabel")?.takeIf { it.isNotBlank() && countryName.isEmpty() }
                ?.let { countryName = it }

            val number = value("numberLabel")?.trim().orEmpty()
            if (!VALID.matches(number)) return@forEach

            val bucket = services.getOrPut(number) { linkedSetOf() }
            readableService(value("serviceLabel"))?.let { bucket.add(it) }
        }

        if (services.isEmpty()) return null

        val lines = services.entries
            // Shortest first: the short ones are the general emergency lines,
            // and those are what someone needs at a glance.
            .sortedWith(compareBy({ it.key.length }, { it.key }))
            .take(MAX_LINES)
            .map { (number, found) -> Found(number, found.toList()) }

        return Result(
            iso = iso.lowercase(),
            countryName = countryName,
            lines = lines,
            fetchedAt = now
        )
    }

    /** Wikidata's wording is for data, not for someone reading it in a hurry. */
    private fun readableService(raw: String?): String? {
        val text = raw?.lowercase()?.trim().orEmpty()
        return when {
            text.isBlank() -> null
            text.contains("police") -> "Police"
            text.contains("fire") -> "Fire"
            text.contains("medical") || text.contains("ambulance") -> "Ambulance"
            text.contains("coast") || text.contains("sea") -> "Coastguard"
            text.contains("mountain") -> "Mountain rescue"
            // An entity id that never resolved to a word says nothing useful.
            text.startsWith("q") && text.drop(1).all { it.isDigit() } -> null
            else -> text.replaceFirstChar { it.uppercase() }
        }
    }

    private fun urlEncode(value: String): String = buildString {
        value.toByteArray(Charsets.UTF_8).forEach { byte ->
            val c = byte.toInt().toChar()
            when {
                c.isLetterOrDigit() || c in "-_.~" -> append(c)
                else -> append('%').append("%02X".format(byte))
            }
        }
    }
}
