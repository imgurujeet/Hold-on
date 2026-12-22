package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fixtures below are shaped from real responses for Nepal, Kenya and Peru.
 * They are messy on purpose, because the live data is: the same number listed
 * once per service, numbers with no service at all, and unresolved entity ids
 * where a word should be.
 */
class HelplineLookupTest {

    private val now = 1_700_000_000_000L

    private fun response(vararg rows: String) = """
        {"head":{"vars":["countryLabel","numberLabel","serviceLabel"]},
         "results":{"bindings":[${rows.joinToString(",")}]}}
    """.trimIndent()

    private fun row(country: String, number: String, service: String? = null): String {
        val serviceJson = service?.let {
            ""","serviceLabel":{"type":"literal","value":"$it"}"""
        }.orEmpty()
        return """{"countryLabel":{"type":"literal","value":"$country"},
                   "numberLabel":{"type":"literal","value":"$number"}$serviceJson}"""
    }

    // ---- the happy case ----

    @Test
    fun aCleanCountryComesThroughIntact() {
        val body = response(
            row("Vietnam", "113", "police"),
            row("Vietnam", "114", "fire department"),
            row("Vietnam", "115", "emergency medical services")
        )
        val result = HelplineLookup.parse(body, "vn", now)!!

        assertEquals("Vietnam", result.countryName)
        assertEquals(3, result.lines.size)
        assertEquals("113", result.lines[0].number)
        assertEquals("Police", result.lines[0].services.single())
        assertEquals("Fire", result.lines[1].services.single())
        assertEquals("Ambulance", result.lines[2].services.single())
    }

    // ---- the mess ----

    @Test
    fun oneNumberListedOncePerServiceBecomesOneEntry() {
        // Kenya really does come back like this: 112 three times over.
        val body = response(
            row("Kenya", "112", "police"),
            row("Kenya", "112", "emergency medical services"),
            row("Kenya", "112", "fire department"),
            row("Kenya", "999", "police")
        )
        val result = HelplineLookup.parse(body, "ke", now)!!

        assertEquals(2, result.lines.size)
        val first = result.lines.first { it.number == "112" }
        assertEquals(listOf("Police", "Ambulance", "Fire"), first.services)
        // Three services is just "Emergency" to someone reading in a hurry.
        assertEquals("Emergency", first.label)
    }

    @Test
    fun aNumberWithNoServiceIsStillWorthShowing() {
        val body = response(row("Saudi Arabia", "112"))
        val result = HelplineLookup.parse(body, "sa", now)!!
        assertEquals("Emergency", result.lines.single().label)
    }

    @Test
    fun anUnresolvedEntityIdIsNotAServiceName() {
        // When the label service fails you get "Q533806", which would
        // otherwise be printed on a button in an emergency screen.
        val body = response(row("Peru", "105", "Q533806"))
        val result = HelplineLookup.parse(body, "pe", now)!!
        assertTrue(result.lines.single().services.isEmpty())
        assertEquals("Emergency", result.lines.single().label)
    }

    @Test
    fun anythingThatIsNotAShortNumberIsDropped() {
        val body = response(
            row("Nowhere", "http://www.wikidata.org/entity/Q1061257", "police"),
            row("Nowhere", "1-800-555-0100", "police"),
            row("Nowhere", "", "police"),
            row("Nowhere", "12345678901", "police"),
            row("Nowhere", "110", "police")
        )
        val result = HelplineLookup.parse(body, "zz", now)!!
        assertEquals(1, result.lines.size)
        assertEquals("110", result.lines.single().number)
    }

    @Test
    fun theShortestNumbersComeFirst() {
        // The short ones are the general emergency lines, and those are what
        // someone needs at a glance.
        val body = response(
            row("Peru", "1669", "emergency medical services"),
            row("Peru", "105", "police"),
            row("Peru", "116", "fire department")
        )
        val result = HelplineLookup.parse(body, "pe", now)!!
        assertEquals(listOf("105", "116", "1669"), result.lines.map { it.number })
    }

    @Test
    fun theListIsCappedSoTheScreenStaysReadable() {
        val rows = (10..30).map { row("Somewhere", "$it", "police") }.toTypedArray()
        val result = HelplineLookup.parse(response(*rows), "zz", now)!!
        assertEquals(HelplineLookup.MAX_LINES, result.lines.size)
    }

    // ---- failure ----

    @Test
    fun nothingUsableMeansNothingShown() {
        // Null, not an empty card: a country panel with no numbers in it
        // looks like a bug and tells nobody anything.
        assertNull(HelplineLookup.parse(response(), "zz", now))
        assertNull(HelplineLookup.parse("not json at all", "zz", now))
        assertNull(HelplineLookup.parse("", "zz", now))
        assertNull(HelplineLookup.parse("""{"results":{}}""", "zz", now))
    }

    @Test
    fun aResponseOfOnlyRubbishNumbersIsTreatedAsNothing() {
        val body = response(row("Nowhere", "not-a-number", "police"))
        assertNull(HelplineLookup.parse(body, "zz", now))
    }

    // ---- the query ----

    @Test
    fun onlyTheCountryCodeIsSentAnywhere() {
        // The privacy line: a lookup must never carry a location, an identity
        // or anything else off the phone.
        val url = HelplineLookup.endpointFor("np")
        assertTrue(url.startsWith("https://query.wikidata.org/sparql"))
        assertTrue(HelplineLookup.queryFor("np").contains("\"NP\""))
        assertFalse(url.contains("lat"))
        assertFalse(url.contains("@"))
    }

    @Test
    fun theCodeIsNormalisedBeforeItGoesIntoTheQuery() {
        assertTrue(HelplineLookup.queryFor("np").contains("\"NP\""))
        assertTrue(HelplineLookup.queryFor("NPX").contains("\"NP\""))
    }

    // ---- staleness ----

    @Test
    fun aLookupGoesStaleAfterAMonthButStillWorksMeanwhile() {
        val fresh = HelplineLookup.Result("np", "Nepal", emptyList(), now)
        assertFalse(fresh.isStale(now + 1000))
        assertTrue(fresh.isStale(now + HelplineLookup.STALE_AFTER_MS + 1))
    }
}
