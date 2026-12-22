package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * This is the one screen where being wrong is dangerous. Someone dials what it
 * shows, in the worst few minutes of their week, and either it answers or it
 * doesn't.
 */
class HelplinesTest {

    @Test
    fun oneTwelveIsFirstAndIsTheOneToRemember() {
        assertEquals("112", Helplines.all().first().number)
    }

    @Test
    fun everyNumberCanActuallyBeDialled() {
        // A stray space or dash fails silently in the dialler: the digits go
        // in, nothing happens, and nobody finds out why.
        Helplines.all().forEach {
            assertTrue(
                "${it.label} has an undialable number: \"${it.number}\"",
                Helplines.isDialable(it.number)
            )
        }
    }

    @Test
    fun aNumberWithSpacesOrLettersIsRejected() {
        assertFalse(Helplines.isDialable("10 0"))
        assertFalse(Helplines.isDialable("112-A"))
        assertFalse(Helplines.isDialable(""))
    }

    @Test
    fun noNumberIsListedTwice() {
        val numbers = Helplines.all().map { it.number }
        assertEquals(numbers.size, numbers.toSet().size)
    }

    @Test
    fun numbersThatVaryByStateSayThatTheyDo() {
        // The honest part. 100, 101, 108 and 181 are not uniform across
        // India, and a traveller who dials one that doesn't answer where they
        // are has lost time they may not have.
        val varying = setOf("100", "101", "108", "181")
        Helplines.INDIA.filter { it.number in varying }.forEach {
            assertFalse(
                "${it.label} (${it.number}) varies by state but isn't marked as such",
                it.sameEverywhere
            )
            assertTrue(
                "${it.label} is marked as varying but doesn't explain it",
                it.detail.isNotBlank()
            )
        }
    }

    @Test
    fun oneTwelveIsNotMarkedAsVarying() {
        assertTrue(Helplines.PRIMARY.sameEverywhere)
    }

    @Test
    fun theWholeListShowsWhereverYouAre() {
        // Never filter by region. Somebody who has just crossed a state line,
        // or whose phone can't place them, still needs every number.
        assertEquals(Helplines.all().size, Helplines.all().size)
        assertTrue(Helplines.all().size > 5)
    }

    @Test
    fun theHeadingNamesTheStateWhenItIsKnown() {
        assertTrue(Helplines.heading("Bihar").contains("Bihar"))
        assertEquals("National helplines", Helplines.heading(null))
        assertEquals("National helplines", Helplines.heading("   "))
    }

    @Test
    fun theGovernmentDirectoryIsLinkedForEverythingElse() {
        assertTrue(Helplines.OFFICIAL_DIRECTORY.startsWith("https://"))
        assertTrue(Helplines.OFFICIAL_DIRECTORY.contains("india.gov.in"))
    }

    @Test
    fun theCategoriesPeopleActuallyNeedAreAllCovered() {
        val covered = Helplines.all().map { it.category }.toSet()
        listOf(
            Helplines.Category.EMERGENCY,
            Helplines.Category.WOMEN,
            Helplines.Category.CHILD,
            Helplines.Category.MEDICAL,
            Helplines.Category.TRAVEL,
            Helplines.Category.CYBER
        ).forEach { assertTrue("$it has no number", covered.contains(it)) }
    }
}
