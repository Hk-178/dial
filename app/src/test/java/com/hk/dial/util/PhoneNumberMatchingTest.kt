package com.hk.dial.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saved vs dialled formats for Indian, UAE, UK and US numbers. */
class PhoneNumberMatchingTest {
    private val interpreter = LibPhoneNumberInterpreter

    private fun assertSame(country: String, saved: String, dialled: String) {
        val savedKey = phoneMatchKey(saved, country, interpreter)
        val dialledKey = phoneMatchKey(dialled, country, interpreter)
        assertEquals("$saved vs $dialled ($country)", savedKey, dialledKey)
        assertTrue("$saved vs $dialled ($country)", sameNumber(saved, dialled, country, interpreter))
        assertTrue("$dialled vs $saved ($country)", sameNumber(dialled, saved, country, interpreter))
    }

    @Test
    fun `india saved and dialled formats match`() {
        assertSame("IN", "+91 98765 43210", "098765 43210")
        assertSame("IN", "9876543210", "098765 43210")
        assertSame("IN", "+919876543210", "98765 43210")
    }

    @Test
    fun `uae saved and dialled formats match`() {
        assertSame("AE", "+971 50 123 4567", "050 123 4567")
        assertSame("AE", "0501234567", "+971501234567")
    }

    @Test
    fun `uk saved and dialled formats match`() {
        assertSame("GB", "+44 7911 123456", "07911 123456")
        assertSame("GB", "07911123456", "+447911123456")
    }

    @Test
    fun `us saved and dialled formats match`() {
        assertSame("US", "+1 415 555 2671", "(415) 555-2671")
        assertSame("US", "1-415-555-2671", "415 555 2671")
    }

    @Test
    fun `short codes fall back to exact digits`() {
        assertEquals("112", phoneMatchKey("112", "IN", interpreter))
        assertTrue(sameNumber("112", "1-1-2", "IN", interpreter))
        assertFalse(sameNumber("112", "911", "IN", interpreter))
    }

    @Test
    fun `different numbers do not match`() {
        assertFalse(sameNumber("+91 98765 43210", "+91 98765 43211", "IN", interpreter))
        assertFalse(sameNumber("+971 50 123 4567", "+971 50 123 4568", "AE", interpreter))
        assertFalse(sameNumber("+44 7911 123456", "+44 7911 123457", "GB", interpreter))
        assertFalse(sameNumber("+1 415 555 2671", "+1 415 555 2672", "US", interpreter))
    }
}
