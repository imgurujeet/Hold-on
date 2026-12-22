package com.silentchaos.holdon.safety

/**
 * The numbers worth having when you are somewhere you don't know.
 *
 * These are **bundled, not fetched**. A helpline list that needs a working
 * connection is useless at the moment it is wanted, and this is the one screen
 * in the app that has to open with no signal, no data and a flat mood. It is
 * also the one place where being wrong is dangerous, so the list is short,
 * sourced, and honest about what varies.
 *
 * Nothing here dials by itself. Every number opens the dialler with the digits
 * filled in and waits for a human to press call — an app that places emergency
 * calls on its own is a public nuisance one false positive later.
 */
object Helplines {

    enum class Category { EMERGENCY, WOMEN, CHILD, MEDICAL, TRAVEL, CYBER }

    data class Helpline(
        val id: String,
        val label: String,
        val number: String,
        val detail: String,
        val category: Category,
        /**
         * False when the number differs by state, or is being merged into 112
         * at a different pace in different places. The screen says so rather
         * than presenting a number that may not answer where you are.
         */
        val sameEverywhere: Boolean = true
    )

    /**
     * The one number to remember.
     *
     * India's single emergency number under the Emergency Response Support
     * System, run by the Ministry of Home Affairs: police, fire and ambulance
     * through one call. It is first, biggest, and the thing the screen leads
     * with, because remembering one number under stress is realistic and
     * remembering nine is not.
     */
    val PRIMARY = Helpline(
        id = "112",
        label = "Emergency",
        number = "112",
        detail = "Police, fire and ambulance. Works nationwide, and from a locked phone.",
        category = Category.EMERGENCY
    )

    /**
     * India's national helplines.
     *
     * Deliberately not a list of every state's own control room. Those run to
     * dozens of numbers that change without notice, and shipping an unverified
     * one is worse than shipping none: somebody dials it in an emergency and
     * nothing answers. 112 reaches all of them, and the screen links to the
     * government's own directory for the rest.
     */
    val INDIA = listOf(
        Helpline(
            id = "women",
            label = "Women",
            number = "181",
            detail = "Women in distress. Available in most states, though not all.",
            category = Category.WOMEN,
            sameEverywhere = false
        ),
        Helpline(
            id = "child",
            label = "Child",
            number = "1098",
            detail = "Childline, for a child in danger or in need of help.",
            category = Category.CHILD
        ),
        Helpline(
            id = "police",
            label = "Police",
            number = "100",
            detail = "The older police line. Being merged into 112, at different " +
                    "speeds in different states.",
            category = Category.EMERGENCY,
            sameEverywhere = false
        ),
        Helpline(
            id = "fire",
            label = "Fire",
            number = "101",
            detail = "The older fire line. Being merged into 112.",
            category = Category.EMERGENCY,
            sameEverywhere = false
        ),
        Helpline(
            id = "ambulance",
            label = "Ambulance",
            number = "108",
            detail = "Free government ambulance in most states. Some use 102 instead.",
            category = Category.MEDICAL,
            sameEverywhere = false
        ),
        Helpline(
            id = "cyber",
            label = "Cyber fraud",
            number = "1930",
            detail = "Money taken online. Call within hours — the sooner, the more " +
                    "can be frozen.",
            category = Category.CYBER
        ),
        Helpline(
            id = "rail",
            label = "Railways",
            number = "139",
            detail = "Trains: security, medical help and enquiries.",
            category = Category.TRAVEL
        ),
        Helpline(
            id = "road",
            label = "Highway",
            number = "1033",
            detail = "Accidents and breakdowns on national highways.",
            category = Category.TRAVEL,
            sameEverywhere = false
        )
    )

    /** What to search for in a map app, when a person is better than a number. */
    enum class NearbySearch(val label: String, val query: String) {
        HOSPITAL("Hospital", "hospital"),
        POLICE("Police station", "police station"),
        PHARMACY("Pharmacy", "pharmacy open now")
    }

    /** The government's own directory, for anything not bundled here. */
    const val OFFICIAL_DIRECTORY = "https://www.india.gov.in/directory/helpline"

    /**
     * Everything to show, primary first.
     *
     * Region is used for the heading only — "showing numbers for Bihar" — and
     * never to hide a number. A traveller who has just crossed a state line,
     * or whose phone cannot work out where it is, must still see the full list.
     */
    fun all(): List<Helpline> = listOf(PRIMARY) + INDIA

    fun heading(region: String?): String = when {
        region.isNullOrBlank() -> "National helplines"
        else -> "National helplines · you're in $region"
    }

    /** Dialable means digits only: anything else would fail silently in the dialler. */
    fun isDialable(number: String): Boolean =
        number.isNotBlank() && number.all { it.isDigit() }
}
