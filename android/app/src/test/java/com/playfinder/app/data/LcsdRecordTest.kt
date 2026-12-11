package com.playfinder.app.data

import com.playfinder.app.data.remote.dto.LcsdRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LcsdRecordTest {
    @Test
    fun `available parses to int`() {
        val r = LcsdRecord(available = "12")
        assertEquals(12, r.available?.toInt())
    }

    @Test
    fun `empty available defaults to zero`() {
        val r = LcsdRecord(available = "")
        assertEquals(0, r.available?.toIntOrNull() ?: 0)
    }

    @Test
    fun `null upstream field is tolerated`() {
        val r = LcsdRecord(available = null, venueNameTc = null)
        assertNull(r.available)
        assertNull(r.venueNameTc)
    }

    @Test
    fun `available with whitespace and decimal parses`() {
        val r = LcsdRecord(available = " 6.0 ")
        val parsed = r.available?.trim()?.let { it.toIntOrNull() ?: it.toDoubleOrNull()?.toInt() } ?: 0
        assertEquals(6, parsed)
    }

    @Test
    fun `garbage available defaults to zero`() {
        val r = LcsdRecord(available = "many")
        assertEquals(0, r.available?.trim()?.toIntOrNull() ?: 0)
    }

}
