package com.ariful.euthopiar.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpRangeValidatorTest {

    @Test
    fun parseContentRange_validFiniteTotal_parsesAccurately() {
        val parsed = HttpRangeValidator.parseContentRange("bytes 1024-2047/4096")
        assertNotNull(parsed)
        assertEquals(1024L, parsed!!.start)
        assertEquals(2047L, parsed.end)
        assertEquals(4096L, parsed.total)
    }

    @Test
    fun parseContentRange_wildcardTotal_returnsMinusOneTotal() {
        val parsed = HttpRangeValidator.parseContentRange("BYTES 0-511/*")
        assertNotNull(parsed)
        assertEquals(0L, parsed!!.start)
        assertEquals(511L, parsed.end)
        assertEquals(-1L, parsed.total)
    }

    @Test
    fun parseContentRange_invalidOrUnsatisfiable_returnsNull() {
        assertNull(HttpRangeValidator.parseContentRange(null))
        assertNull(HttpRangeValidator.parseContentRange(""))
        assertNull(HttpRangeValidator.parseContentRange("bytes */1024"))
        assertNull(HttpRangeValidator.parseContentRange("bytes 500-400/1024"))
        assertNull(HttpRangeValidator.parseContentRange("bytes 0-1024/1024"))
    }

    @Test
    fun entityValidators_detectStrongMismatch_andAllowWeakOrEmpty() {
        assertTrue(HttpRangeValidator.isStrongEtagMatch("\"abc\"", "\"abc\""))
        assertFalse(HttpRangeValidator.isStrongEtagMatch("\"abc\"", "\"xyz\""))
        assertTrue(HttpRangeValidator.isStrongEtagMatch("W/\"abc\"", "\"xyz\""))
        assertTrue(HttpRangeValidator.isStrongEtagMatch("", "\"xyz\""))

        assertTrue(HttpRangeValidator.isLastModifiedMatch("Wed, 21 Oct 2015 07:28:00 GMT", "wed, 21 oct 2015 07:28:00 gmt"))
        assertFalse(HttpRangeValidator.isLastModifiedMatch("Wed, 21 Oct 2015 07:28:00 GMT", "Thu, 22 Oct 2015 07:28:00 GMT"))
    }

    @Test
    fun sanitizeUrlForLog_masksSensitiveQueryParametersAndStripsPipeHeaders() {
        val sanitized = HttpRangeValidator.sanitizeUrlForLog(
            "https://cdn.example.com/stream.mkv?token=secret123&quality=1080&X-Amz-Signature=deadbeef#frag|User-Agent=foo"
        )
        assertFalse(sanitized.contains("secret123"))
        assertFalse(sanitized.contains("deadbeef"))
        assertFalse(sanitized.contains("User-Agent"))
        assertTrue(sanitized.contains("quality=1080"))
        assertTrue(sanitized.contains("token=<redacted>"))
    }
}
