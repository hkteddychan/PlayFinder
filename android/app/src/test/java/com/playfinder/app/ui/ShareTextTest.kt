package com.playfinder.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTextTest {

    @Test
    fun `slot summary carries venue district slot and availability`() {
        val text = ShareText.slotSummary(
            sportLabel = "羽毛球",
            venue = "香港公園體育館",
            district = "中西區",
            facility = "羽毛球場",
            location = "主場",
            date = "2026-12-12",
            startTime = "07:00",
            endTime = "08:00",
            available = 6
        )
        assertTrue(text.contains("羽毛球 香港公園體育館"))
        assertTrue(text.contains("中西區 · 羽毛球場 · 主場"))
        assertTrue(text.contains("2026-12-12 07:00–08:00 · 餘 6 位"))
        assertTrue(text.endsWith(ShareText.PLAYFINDER_URL))
    }

    @Test
    fun `slot summary says full and drops blank place parts`() {
        val text = ShareText.slotSummary(
            sportLabel = "",
            venue = "維多利亞公園",
            district = "",
            facility = "",
            location = "",
            date = "2026-12-12",
            startTime = "19:00",
            endTime = "20:00",
            available = 0
        )
        assertTrue(text.startsWith("維多利亞公園"))
        assertTrue(text.contains("已滿"))
        assertFalse(text.contains("餘 0 位"))
        // Title, detail and link only: no empty place line.
        assertEquals(3, text.lines().size)
    }

    @Test
    fun `activity summary prefers the enrolment url`() {
        val text = ShareText.activitySummary(
            name = "家庭定向尋寶樂",
            type = "野外定向",
            district = "東區",
            venue = "愛秩序灣海濱花園",
            startDate = "2026-12-14",
            startTime = "14:00",
            endTime = "15:30",
            placesLeft = 20,
            quota = 200,
            url = "https://www.smartplay.lcsd.gov.hk/programme/detail?activityNo=EN260058OTR"
        )
        assertTrue(text.contains("家庭定向尋寶樂"))
        assertTrue(text.contains("餘 20/200 位"))
        assertTrue(text.endsWith("activityNo=EN260058OTR"))
    }

    @Test
    fun `activity summary falls back to PlayFinder link and full state`() {
        val text = ShareText.activitySummary(
            name = "太極班",
            type = "",
            district = "",
            venue = "",
            startDate = "2026-12-15",
            startTime = "09:00",
            endTime = "10:00",
            placesLeft = 0,
            quota = 30,
            url = "  "
        )
        assertTrue(text.contains("已滿"))
        assertTrue(text.endsWith(ShareText.PLAYFINDER_URL))
    }
}
