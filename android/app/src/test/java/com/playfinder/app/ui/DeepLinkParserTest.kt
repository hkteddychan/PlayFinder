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
    fun `every known tab parses`() {
        for (tab in DeepLinkContract.TABS) {
            assertEquals(
                tab,
                DeepLinkParser.parse(mapOf(DeepLinkContract.EXTRA_TAB to tab))?.tab
            )
        }
    }
}
