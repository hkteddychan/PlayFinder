package com.playfinder.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkParserTest {

    @Test
    fun `notification extras parse to home venue and sport`() {
        val target = DeepLinkParser.parse(
            mapOf(
                DeepLinkContract.EXTRA_TAB to "home",
                DeepLinkContract.EXTRA_VENUE to "香港公園體育館",
                DeepLinkContract.EXTRA_SPORT to "Badminton"
            )
        )
        assertEquals(
            DeepLinkTarget("home", "香港公園體育館", "badminton"),
            target
        )
    }

    @Test
    fun `missing or unknown tab is ignored`() {
        assertNull(DeepLinkParser.parse(emptyMap()))
        assertNull(
            DeepLinkParser.parse(mapOf(DeepLinkContract.EXTRA_TAB to "nope"))
        )
        assertNull(
            DeepLinkParser.parse(mapOf(DeepLinkContract.EXTRA_TAB to null))
        )
    }

    @Test
    fun `blank and oversized extras are dropped not fatal`() {
        val target = DeepLinkParser.parse(
            mapOf(
                DeepLinkContract.EXTRA_TAB to " alerts ",
                DeepLinkContract.EXTRA_VENUE to "   ",
                DeepLinkContract.EXTRA_SPORT to "x".repeat(101)
            )
        )
        assertEquals(DeepLinkTarget("alerts", null, null), target)
    }

    @Test
    fun `malformed tab values never throw and are rejected`() {
        for (bad in listOf("", " ", "home/evil", "home?x=1", "🏠", "x".repeat(500))) {
            assertNull(DeepLinkParser.parse(mapOf(DeepLinkContract.EXTRA_TAB to bad)))
        }
        assertEquals(
            "home",
            DeepLinkParser.parse(mapOf(DeepLinkContract.EXTRA_TAB to " HOME "))?.tab
        )
    }

    @Test
    fun `special character venue names survive intact`() {
        for (venue in listOf(
            "香港公園體育館（主場）", "O'Brien Sports Centre", "場地 & 設施",
            "100% 滿", "a+b=c", "🏸 羽毛球場", "line1\nline2"
        )) {
            val target = DeepLinkParser.parse(
                mapOf(
                    DeepLinkContract.EXTRA_TAB to "home",
                    DeepLinkContract.EXTRA_VENUE to "  $venue  "
                )
            )
            assertEquals(venue, target?.venue)
        }
    }

    @Test
    fun `boundary length extras parse at exactly the limit`() {
        val venue = "場".repeat(DeepLinkContract.MAX_EXTRA_LENGTH)
        val target = DeepLinkParser.parse(
            mapOf(
                DeepLinkContract.EXTRA_TAB to "home",
                DeepLinkContract.EXTRA_VENUE to venue,
                DeepLinkContract.EXTRA_SPORT to " BADMINTON "
            )
        )
        assertEquals(venue, target?.venue)
        assertEquals("badminton", target?.sport)
    }

    @Test
    fun `unknown and null extras are ignored safely`() {
        val target = DeepLinkParser.parse(
            mapOf(
                DeepLinkContract.EXTRA_TAB to "settings",
                DeepLinkContract.EXTRA_VENUE to null,
                DeepLinkContract.EXTRA_SPORT to null,
                "com.example.extra.INJECTED" to "home",
                "" to "home"
            )
        )
        assertEquals(DeepLinkTarget("settings", null, null), target)
    }

    @Test
    fun `every known tab parses`() {
        for (tab in DeepLinkContract.TABS) {
            assertEquals(
                tab,
                DeepLinkParser.parse(mapOf(DeepLinkContract.EXTRA_TAB to tab))?.tab
            )
        }
    }
}
