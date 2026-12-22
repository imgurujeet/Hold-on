package com.silentchaos.holdon.safety

/**
 * The numbers worth having when you are somewhere you don't know — including
 * a country you don't know.
 *
 * These are **bundled, not fetched**. A helpline list that needs a working
 * connection is useless at the moment it is wanted, and this is the one screen
 * that has to open with no signal, no data and a flat mood.
 *
 * It is also the one place in the app where being wrong is dangerous, so the
 * table holds only numbers that are well established and widely published. For
 * every other country there is [UNIVERSAL], which is not a guess: 112 is part
 * of the GSM standard, handsets dial it even when locked, and where it is not
 * the local number the network generally reroutes it. The screen says which of
 * the two you are looking at, every time.
 *
 * Nothing here dials by itself. Every number opens the dialler with the digits
 * filled in and waits for a human to press call.
 */
object Helplines {

    enum class Category { EMERGENCY, WOMEN, CHILD, MEDICAL, TRAVEL, CYBER, MENTAL }

    data class Helpline(
        val id: String,
        val label: String,
        val number: String,
        val detail: String,
        val category: Category,
        /**
         * False when the number differs within the country, or is being
         * merged into the main one at different speeds in different places.
         * The screen marks these rather than presenting a number that may not
         * answer where you are standing.
         */
        val sameEverywhere: Boolean = true
    )

    data class Country(
        /** ISO 3166-1 alpha-2, lowercase, as the telephony APIs give it. */
        val iso: String,
        val name: String,
        /** The one number to remember here. */
        val primary: Helpline,
        val others: List<Helpline> = emptyList(),
        /**
         * False for [UNIVERSAL]: we do not have this country's own numbers and
         * the screen must say so instead of implying these are local.
         */
        val verified: Boolean = true
    )

    // ------------------------------------------------------------------
    // The fallback, which is a fact rather than a guess
    // ------------------------------------------------------------------

    /**
     * For every country not in the table.
     *
     * 112 is in the GSM standard: handsets dial it when locked, and in
     * countries where it is not the local emergency number the network
     * generally reroutes the call. It is not guaranteed on every network
     * outside the EU, which is why 911 is offered beside it and why the screen
     * says plainly that these are not this country's own numbers.
     */
    val UNIVERSAL = Country(
        iso = "",
        name = "",
        primary = Helpline(
            id = "112",
            label = "Emergency",
            number = "112",
            detail = "Part of the GSM standard. Phones dial it even when locked, and most " +
                    "networks pass it to local emergency services.",
            category = Category.EMERGENCY
        ),
        others = listOf(
            Helpline(
                id = "911",
                label = "Emergency",
                number = "911",
                detail = "The number across North America, and rerouted to local services on " +
                        "many networks elsewhere.",
                category = Category.EMERGENCY,
                sameEverywhere = false
            )
        ),
        verified = false
    )

    // ------------------------------------------------------------------
    // Building blocks
    // ------------------------------------------------------------------

    private fun emergency(number: String, detail: String, sure: Boolean = true) = Helpline(
        id = "primary",
        label = "Emergency",
        number = number,
        detail = detail,
        category = Category.EMERGENCY,
        sameEverywhere = sure
    )

    private fun police(number: String) = Helpline(
        id = "police", label = "Police", number = number,
        detail = "Police directly.", category = Category.EMERGENCY
    )

    private fun fire(number: String) = Helpline(
        id = "fire", label = "Fire", number = number,
        detail = "Fire and rescue directly.", category = Category.EMERGENCY
    )

    /** Several countries answer fire and ambulance on one number. One tile, then. */
    private fun fireAndAmbulance(number: String) = Helpline(
        id = "ambulance", label = "Fire / ambulance", number = number,
        detail = "Fire, rescue and medical emergencies.", category = Category.MEDICAL
    )

    private fun ambulance(number: String) = Helpline(
        id = "ambulance", label = "Ambulance", number = number,
        detail = "Medical emergency directly.", category = Category.MEDICAL
    )

    /** Everywhere 112 is the established single number: the EU and beyond. */
    private fun oneOneTwo(iso: String, name: String, others: List<Helpline> = emptyList()) =
        Country(
            iso = iso,
            name = name,
            primary = emergency(
                "112",
                "Police, fire and ambulance on one number. Works from a locked phone."
            ),
            others = others
        )

    // ------------------------------------------------------------------
    // The table
    // ------------------------------------------------------------------

    private val INDIA = Country(
        iso = "in",
        name = "India",
        primary = emergency(
            "112",
            "Police, fire and ambulance. India's single emergency number, nationwide."
        ),
        others = listOf(
            Helpline(
                "women", "Women", "181",
                "Women in distress. Available in most states, though not all.",
                Category.WOMEN, sameEverywhere = false
            ),
            Helpline(
                "child", "Child", "1098",
                "Childline, for a child in danger or in need of help.",
                Category.CHILD
            ),
            Helpline(
                "police", "Police", "100",
                "The older police line, being merged into 112 at different speeds by state.",
                Category.EMERGENCY, sameEverywhere = false
            ),
            Helpline(
                "fire", "Fire", "101",
                "The older fire line, being merged into 112.",
                Category.EMERGENCY, sameEverywhere = false
            ),
            Helpline(
                "ambulance", "Ambulance", "108",
                "Free government ambulance in most states. Some use 102 instead.",
                Category.MEDICAL, sameEverywhere = false
            ),
            Helpline(
                "cyber", "Cyber fraud", "1930",
                "Money taken online. Call within hours — the sooner, the more can be frozen.",
                Category.CYBER
            ),
            Helpline(
                "rail", "Railways", "139",
                "Trains: security, medical help and enquiries.",
                Category.TRAVEL
            ),
            Helpline(
                "road", "Highway", "1033",
                "Accidents and breakdowns on national highways.",
                Category.TRAVEL, sameEverywhere = false
            )
        )
    )

    /**
     * Countries whose numbers are well established and widely published.
     *
     * Everything absent falls through to [UNIVERSAL] on purpose. A guessed
     * emergency number is worse than none: somebody dials it and nothing
     * answers, and they have lost the minutes it took to find out.
     */
    private val TABLE: Map<String, Country> = listOf(
        INDIA,

        Country(
            "us", "the United States",
            emergency("911", "Police, fire and ambulance."),
            listOf(
                Helpline(
                    "crisis", "Crisis line", "988",
                    "Suicide and crisis lifeline.", Category.MENTAL
                )
            )
        ),
        Country("ca", "Canada", emergency("911", "Police, fire and ambulance.")),
        Country("mx", "Mexico", emergency("911", "Police, fire and ambulance.")),
        Country("ph", "the Philippines", emergency("911", "Police, fire and ambulance.")),

        Country(
            "gb", "the United Kingdom",
            emergency("999", "Police, fire and ambulance."),
            listOf(
                Helpline(
                    "112", "Also works", "112",
                    "Reaches the same operators as 999.", Category.EMERGENCY
                ),
                Helpline(
                    "nonurgent", "Police (non-urgent)", "101",
                    "When nobody is in immediate danger.", Category.EMERGENCY
                ),
                Helpline(
                    "nhs", "Medical advice", "111",
                    "Urgent but not life-threatening.", Category.MEDICAL
                ),
                Helpline(
                    "samaritans", "Crisis line", "116123",
                    "Samaritans, free, day and night.", Category.MENTAL
                )
            )
        ),

        // The EU and the rest of the 112 bloc.
        oneOneTwo("ie", "Ireland"),
        oneOneTwo("de", "Germany"),
        oneOneTwo("fr", "France"),
        oneOneTwo("it", "Italy"),
        oneOneTwo("es", "Spain"),
        oneOneTwo("pt", "Portugal"),
        oneOneTwo("nl", "the Netherlands"),
        oneOneTwo("be", "Belgium"),
        oneOneTwo("at", "Austria"),
        oneOneTwo("pl", "Poland"),
        oneOneTwo("se", "Sweden"),
        oneOneTwo("no", "Norway"),
        oneOneTwo("dk", "Denmark"),
        oneOneTwo("fi", "Finland"),
        oneOneTwo("gr", "Greece"),
        oneOneTwo("cz", "Czechia"),
        oneOneTwo("hu", "Hungary"),
        oneOneTwo("ro", "Romania"),
        oneOneTwo("tr", "Türkiye"),
        oneOneTwo("ru", "Russia"),
        oneOneTwo("id", "Indonesia"),
        oneOneTwo(
            "ch", "Switzerland",
            listOf(police("117"), fire("118"), ambulance("144"))
        ),

        Country(
            "au", "Australia",
            emergency("000", "Police, fire and ambulance."),
            listOf(
                Helpline(
                    "112", "Also works", "112",
                    "From a mobile, routed to 000.", Category.EMERGENCY
                )
            )
        ),
        Country("nz", "New Zealand", emergency("111", "Police, fire and ambulance.")),

        Country(
            "jp", "Japan",
            emergency("110", "Police. Fire and ambulance are both 119."),
            listOf(fireAndAmbulance("119"))
        ),
        Country(
            "cn", "China",
            emergency("110", "Police. Fire is 119, ambulance 120."),
            listOf(fire("119"), ambulance("120"))
        ),
        Country("hk", "Hong Kong", emergency("999", "Police, fire and ambulance.")),
        Country(
            "kr", "South Korea",
            emergency("112", "Police. Fire and ambulance are both 119."),
            listOf(fireAndAmbulance("119"))
        ),
        Country(
            "sg", "Singapore",
            emergency("999", "Police. Fire and ambulance are both 995."),
            listOf(fireAndAmbulance("995"))
        ),
        Country(
            "my", "Malaysia",
            emergency("999", "Police, fire and ambulance."),
            listOf(
                Helpline(
                    "112", "Also works", "112",
                    "From a mobile.", Category.EMERGENCY
                )
            )
        ),
        Country(
            "th", "Thailand",
            emergency("191", "Police. Ambulance is 1669, fire 199."),
            listOf(fire("199"), ambulance("1669"))
        ),

        Country(
            "ae", "the UAE",
            emergency("999", "Police. Ambulance is 998, fire 997."),
            listOf(fire("997"), ambulance("998"))
        ),
        Country("bd", "Bangladesh", emergency("999", "Police, fire and ambulance.")),
        Country(
            "lk", "Sri Lanka",
            emergency("119", "Police. Ambulance is 1990."),
            listOf(ambulance("1990"))
        ),
        Country(
            "pk", "Pakistan",
            emergency("15", "Police. Rescue and ambulance are 1122."),
            listOf(ambulance("1122"))
        ),

        Country(
            "za", "South Africa",
            emergency("10111", "Police. Ambulance is 10177."),
            listOf(
                ambulance("10177"),
                Helpline(
                    "112", "Also works", "112",
                    "From a mobile.", Category.EMERGENCY
                )
            )
        ),
        Country(
            "br", "Brazil",
            emergency("190", "Police. Ambulance is 192, fire 193."),
            listOf(fire("193"), ambulance("192"))
        )
    ).associateBy { it.iso }

    // ------------------------------------------------------------------
    // Lookup
    // ------------------------------------------------------------------

    /**
     * Tidies whatever the phone hands over into a country code.
     *
     * A dual-SIM phone can report its country as "in,in" — one value per slot,
     * comma-joined. Two SIMs are the norm where this app is being built, and
     * an unsplit "in,in" matches nothing, so somebody sitting in Delhi would
     * be shown the generic fallback instead of India's own numbers.
     */
    fun normalise(iso: String?): String = iso
        ?.substringBefore(',')
        ?.trim()
        ?.lowercase()
        ?.take(2)
        .orEmpty()

    /** The country's own numbers, or the universal fallback. Never null. */
    fun forCountry(iso: String?): Country = TABLE[normalise(iso)] ?: UNIVERSAL

    fun isKnown(iso: String?): Boolean = TABLE.containsKey(normalise(iso))

    /** Every country with its own numbers, for the "I'm somewhere else" picker. */
    fun knownCountries(): List<Country> = TABLE.values.sortedBy { it.name }

    /** All of a country's numbers, primary first. */
    fun allFor(country: Country): List<Helpline> = listOf(country.primary) + country.others

    /** What to search for in a map app, when a person is better than a number. */
    enum class NearbySearch(val label: String, val query: String) {
        HOSPITAL("Hospital", "hospital"),
        POLICE("Police station", "police station"),
        PHARMACY("Pharmacy", "pharmacy open now")
    }

    /** The worldwide list, for any country this app doesn't carry. */
    const val WORLD_DIRECTORY =
        "https://en.wikipedia.org/wiki/List_of_emergency_telephone_numbers"

    /** India's government directory, for its state-level helplines. */
    const val INDIA_DIRECTORY = "https://www.india.gov.in/directory/helpline"

    /**
     * [fallbackName] names the country when it isn't one we carry. Naming it
     * is clearer than being coy, as long as the heading still says plainly
     * that these are not that country's own numbers.
     */
    fun heading(country: Country, region: String?, fallbackName: String = ""): String = when {
        !country.verified && fallbackName.isNotBlank() -> "No bundled numbers for $fallbackName"
        !country.verified -> "No numbers bundled for where you are"
        region.isNullOrBlank() -> "Helplines for ${country.name}"
        else -> "Helplines for ${country.name} · you're in $region"
    }

    /** Dialable means digits only: anything else would fail silently in the dialler. */
    fun isDialable(number: String): Boolean =
        number.isNotBlank() && number.all { it.isDigit() }
}
