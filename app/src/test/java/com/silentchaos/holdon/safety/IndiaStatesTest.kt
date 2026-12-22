package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndiaStatesTest {

    @Test
    fun aStateNameFromAGeocoderFindsItsForce() {
        assertEquals("Bihar Police", IndiaStates.forRegion("Bihar")?.force)
        assertEquals("Tamil Nadu Police", IndiaStates.forRegion("Tamil Nadu")?.force)
        assertEquals("West Bengal Police", IndiaStates.forRegion("West Bengal")?.force)
    }

    @Test
    fun theCasingAndSpacingAGeocoderUsesDoesNotMatter() {
        assertEquals("Kerala Police", IndiaStates.forRegion("  KERALA ")?.force)
        assertEquals("Kerala Police", IndiaStates.forRegion("State of Kerala")?.force)
    }

    @Test
    fun delhiIsFoundUnderEveryNameItGetsCalled() {
        // Geocoders return all three of these for the same place.
        listOf(
            "Delhi",
            "New Delhi",
            "National Capital Territory of Delhi"
        ).forEach {
            assertEquals("$it should find Delhi Police", "Delhi Police", IndiaStates.forRegion(it)?.force)
        }
    }

    @Test
    fun theAmpersandInJammuAndKashmirIsNotAnObstacle() {
        assertEquals("Jammu & Kashmir Police", IndiaStates.forRegion("Jammu & Kashmir")?.force)
        assertEquals("Jammu & Kashmir Police", IndiaStates.forRegion("Jammu and Kashmir")?.force)
    }

    @Test
    fun somewhereThatIsNotAnIndianStateFindsNothing() {
        // The screen must show no state card rather than guess at the
        // nearest-looking one.
        assertNull(IndiaStates.forRegion("Dhaka Division"))
        assertNull(IndiaStates.forRegion("Bavaria"))
        assertNull(IndiaStates.forRegion(""))
        assertNull(IndiaStates.forRegion(null))
    }

    @Test
    fun everyLinkIsAGovernmentDomainOverHttps() {
        // The point of a link instead of a number is that it goes somewhere
        // that can be held to it. A .com would defeat that.
        IndiaStates.all().forEach {
            assertTrue(
                "${it.name}: ${it.url}",
                it.url.startsWith("https://") &&
                        (it.url.contains(".gov.in") || it.url.contains(".nic.in"))
            )
        }
    }

    @Test
    fun noStateIsListedTwice() {
        val names = IndiaStates.all().map { it.name }
        assertEquals(names.size, names.toSet().size)
        assertTrue(IndiaStates.count() >= 25)
    }
}
