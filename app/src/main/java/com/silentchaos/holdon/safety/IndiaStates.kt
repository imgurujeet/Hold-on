package com.silentchaos.holdon.safety

/**
 * The state you are standing in, and the one authority that can answer for it.
 *
 * India's emergency numbers are national by design: the ERSS programme is
 * folding 100, 101 and 108 into 112 everywhere. What genuinely differs by
 * state is thin, and worse, it is published inconsistently — Bihar Police's
 * own site lists the women's helpline as 1091 in its emergency table and 181
 * in its header, and the third-party directories disagree with both.
 *
 * So this file does not invent a per-state number table. It gives the state's
 * name and a link to that state's own police site, which is the body that can
 * actually answer. Every URL here was checked to be a live `.gov.in` or
 * `.nic.in` host — government-only domains, which is what makes the link
 * worth more than a number somebody half-remembered.
 */
object IndiaStates {

    data class State(
        val name: String,
        /** The state police force, and its official site. */
        val force: String,
        val url: String,
        /** Other spellings a geocoder may hand back. */
        val aliases: List<String> = emptyList()
    )

    private val ALL = listOf(
        State("Andhra Pradesh", "Andhra Pradesh Police", "https://appolice.gov.in"),
        State("Arunachal Pradesh", "Arunachal Pradesh Police", "https://arunpol.nic.in"),
        State("Assam", "Assam Police", "https://police.assam.gov.in"),
        State("Bihar", "Bihar Police", "https://police.bihar.gov.in"),
        State("Chandigarh", "Chandigarh Police", "https://chandigarhpolice.gov.in"),
        State("Chhattisgarh", "Chhattisgarh Police", "https://cgpolice.gov.in"),
        State(
            "Delhi", "Delhi Police", "https://delhipolice.gov.in",
            aliases = listOf("national capital territory of delhi", "nct of delhi", "new delhi")
        ),
        State("Gujarat", "Gujarat Police", "https://police.gujarat.gov.in"),
        State("Haryana", "Haryana Police", "https://haryanapolice.gov.in"),
        State(
            "Himachal Pradesh", "Himachal Pradesh Police", "https://himachal.nic.in"
        ),
        State(
            "Jammu and Kashmir", "Jammu & Kashmir Police", "https://jkpolice.gov.in",
            aliases = listOf("jammu & kashmir", "jammu and kashmir")
        ),
        State("Jharkhand", "Jharkhand Police", "https://jhpolice.gov.in"),
        State("Karnataka", "Karnataka State Police", "https://ksp.karnataka.gov.in"),
        State("Kerala", "Kerala Police", "https://keralapolice.gov.in"),
        State("Madhya Pradesh", "Madhya Pradesh Police", "https://mppolice.gov.in"),
        State("Maharashtra", "Maharashtra Police", "https://mahapolice.gov.in"),
        State("Meghalaya", "Meghalaya Police", "https://megpolice.gov.in"),
        State("Odisha", "Odisha Police", "https://police.odisha.gov.in"),
        State("Puducherry", "Puducherry Police", "https://police.py.gov.in"),
        State("Punjab", "Punjab Police", "https://punjabpolice.gov.in"),
        State("Rajasthan", "Rajasthan Police", "https://police.rajasthan.gov.in"),
        State("Tamil Nadu", "Tamil Nadu Police", "https://police.tn.gov.in"),
        State("Telangana", "Telangana Police", "https://tspolice.gov.in"),
        State(
            "Uttar Pradesh", "Uttar Pradesh Police", "https://uppolice.gov.in"
        ),
        State(
            "Uttarakhand", "Uttarakhand Police",
            "https://uttarakhandpolice.uk.gov.in"
        ),
        State("West Bengal", "West Bengal Police", "https://wbpolice.gov.in")
    )

    /**
     * Matches whatever a geocoder calls the place.
     *
     * Geocoders are not consistent: Delhi comes back as "Delhi", "New Delhi"
     * or "National Capital Territory of Delhi" depending on the day and the
     * provider, so aliases do real work here.
     */
    fun forRegion(region: String?): State? {
        val needle = normalise(region) ?: return null
        return ALL.firstOrNull { state ->
            normalise(state.name) == needle || state.aliases.any { normalise(it) == needle }
        } ?: ALL.firstOrNull { state ->
            // "Bihar Division" or "State of Kerala" should still land.
            val name = normalise(state.name) ?: return@firstOrNull false
            needle.contains(name)
        }
    }

    fun count(): Int = ALL.size

    fun all(): List<State> = ALL

    private fun normalise(value: String?): String? = value
        ?.lowercase()
        ?.replace("state of", "")
        ?.replace("&", "and")
        ?.filter { it.isLetterOrDigit() || it.isWhitespace() }
        ?.trim()
        ?.replace(Regex("\\s+"), " ")
        ?.takeIf { it.isNotBlank() }
}
