package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * This is the one screen where being wrong is dangerous. Someone dials what it
 * shows, in the worst few minutes of their week, and either it answers or it
 * doesn't.
 */
class HelplinesTest {

    private val india = Helplines.forCountry("in")

    // ---- the numbers themselves ----

    @Test
    fun everyNumberInEveryCountryCanActuallyBeDialled() {
        // A stray space or dash fails silently in the dialler: the digits go
        // in, nothing happens, and nobody finds out why.
        Helplines.knownCountries().forEach { country ->
            Helplines.allFor(country).forEach {
                assertTrue(
                    "${country.name}: ${it.label} has an undialable number \"${it.number}\"",
                    Helplines.isDialable(it.number)
                )
            }
        }
        Helplines.allFor(Helplines.UNIVERSAL).forEach {
            assertTrue(Helplines.isDialable(it.number))
        }
    }

    @Test
    fun aNumberWithSpacesOrLettersIsRejected() {
        assertFalse(Helplines.isDialable("10 0"))
        assertFalse(Helplines.isDialable("116 123"))
        assertFalse(Helplines.isDialable("112-A"))
        assertFalse(Helplines.isDialable(""))
    }

    @Test
    fun noCountryListsTheSameNumberTwice() {
        Helplines.knownCountries().forEach { country ->
            val numbers = Helplines.allFor(country).map { it.number }
            assertEquals(
                "${country.name} repeats a number",
                numbers.size, numbers.toSet().size
            )
        }
    }

    @Test
    fun everyCountryHasSomethingToDial() {
        Helplines.knownCountries().forEach {
            assertTrue("${it.name} has no primary number", it.primary.number.isNotBlank())
        }
    }

    // ---- the country lookup ----

    @Test
    fun theCountryDecidesTheNumbers() {
        // The bug this replaces: the screen showed India's numbers to
        // everybody, everywhere.
        assertEquals("911", Helplines.forCountry("us").primary.number)
        assertEquals("999", Helplines.forCountry("gb").primary.number)
        assertEquals("000", Helplines.forCountry("au").primary.number)
        assertEquals("110", Helplines.forCountry("jp").primary.number)
        assertEquals("191", Helplines.forCountry("th").primary.number)
        assertEquals("112", india.primary.number)
    }

    @Test
    fun theCodeIsReadWhateverCaseItArrivesIn() {
        assertEquals("911", Helplines.forCountry("US").primary.number)
        assertEquals("911", Helplines.forCountry(" us ").primary.number)
    }

    @Test
    fun aDualSimPhoneStillGetsItsOwnCountry() {
        // A real phone reported "in,in": one value per SIM slot, comma-joined.
        // Unsplit, that matches nothing, and somebody in Delhi is shown the
        // generic fallback instead of India's own numbers.
        assertEquals("112", Helplines.forCountry("in,in").primary.number)
        assertEquals("911", Helplines.forCountry("us,us").primary.number)
        assertTrue(Helplines.isKnown("in,in"))
        // Two different countries in two slots: the first is the best guess.
        assertEquals("112", Helplines.forCountry("in,us").primary.number)
    }

    @Test
    fun anUnknownCountryFallsBackRatherThanShowingSomeoneElsesNumbers() {
        // Showing India's 1098 to somebody in Peru is worse than showing
        // nothing: it reads as local, and it is not.
        val unknown = Helplines.forCountry("pe")
        assertEquals(Helplines.UNIVERSAL, unknown)
        assertFalse(unknown.verified)
        assertEquals("112", unknown.primary.number)
    }

    @Test
    fun noCountryAtAllStillGivesSomethingThatWorks() {
        listOf(null, "", "   ", "zz").forEach {
            val country = Helplines.forCountry(it)
            assertEquals("112", country.primary.number)
            assertFalse(country.verified)
        }
    }

    @Test
    fun theFallbackIsNeverPresentedAsLocal() {
        // The honesty rule: if we don't have the country's own numbers, the
        // heading has to say so rather than implying these are theirs. Naming
        // the country is fine; claiming the numbers are its own is not.
        val unnamed = Helplines.heading(Helplines.forCountry("pe"), "Lima")
        assertTrue(unnamed.contains("No numbers bundled"))
        assertFalse(unnamed.startsWith("Helplines for"))

        val named = Helplines.heading(Helplines.forCountry("pe"), "Lima", "Peru")
        assertTrue(named.contains("No bundled numbers"))
        assertTrue(named.contains("Peru"))
        assertFalse(named.startsWith("Helplines for"))
    }

    @Test
    fun aBundledCountryIgnoresTheFallbackName() {
        // A name passed in must never override a country we actually carry.
        val heading = Helplines.heading(india, "Bihar", "Somewhere Else")
        assertTrue(heading.contains("India"))
        assertFalse(heading.contains("Somewhere Else"))
    }

    @Test
    fun aKnownCountryIsNamedInTheHeading() {
        assertTrue(Helplines.heading(india, null).contains("India"))
        assertTrue(Helplines.heading(india, "Bihar").contains("Bihar"))
        assertTrue(Helplines.heading(Helplines.forCountry("jp"), null).contains("Japan"))
    }

    @Test
    fun isKnownAgreesWithWhatTheLookupReturns() {
        assertTrue(Helplines.isKnown("in"))
        assertTrue(Helplines.isKnown("GB"))
        assertFalse(Helplines.isKnown("pe"))
        assertFalse(Helplines.isKnown(null))
    }

    // ---- honesty about what varies ----

    @Test
    fun indiasNumbersThatVaryByStateSayThatTheyDo() {
        val varying = setOf("100", "101", "108", "181")
        india.others.filter { it.number in varying }.forEach {
            assertFalse(
                "${it.label} (${it.number}) varies by state but isn't marked",
                it.sameEverywhere
            )
        }
    }

    @Test
    fun theSingleNumbersAreNotMarkedAsVarying() {
        listOf("in", "us", "gb", "au", "de").forEach {
            assertTrue("$it", Helplines.forCountry(it).primary.sameEverywhere)
        }
    }

    @Test
    fun theWholeListIsShownNeverFilteredByRegion() {
        // Somebody who just crossed a state line, or whose phone can't place
        // them, still needs every number the country has.
        assertTrue(Helplines.allFor(india).size > 5)
    }

    @Test
    fun indiaKeepsItsOwnExtrasAndOthersDoNotInheritThem() {
        assertTrue(india.others.any { it.category == Helplines.Category.CHILD })
        assertTrue(india.others.any { it.category == Helplines.Category.CYBER })
        // Germany must not be shown India's childline.
        val germany = Helplines.forCountry("de")
        assertTrue(germany.others.none { it.number == "1098" })
        assertNotEquals(india.others.size, germany.others.size)
    }

    @Test
    fun bothDirectoriesAreRealLinks() {
        assertTrue(Helplines.WORLD_DIRECTORY.startsWith("https://"))
        assertTrue(Helplines.INDIA_DIRECTORY.startsWith("https://"))
    }

    @Test
    fun thePickerListsCountriesInAnOrderAPersonCanScan() {
        val names = Helplines.knownCountries().map { it.name }
        assertEquals(names.sorted(), names)
        assertTrue(names.size > 20)
    }
}
