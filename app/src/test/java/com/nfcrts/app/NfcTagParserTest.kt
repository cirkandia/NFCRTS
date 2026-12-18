package com.nfcrts.app

import com.nfcrts.app.nfc.NfcTagParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class NfcTagParserTest {

    @Test
    fun parsesValidBoundaryIds() {
        assertEquals(0, NfcTagParser.parseIdFromText("0").getOrThrow())
        assertEquals(425, NfcTagParser.parseIdFromText("  425 \n").getOrThrow())
        assertEquals(800, NfcTagParser.parseIdFromText("800").getOrThrow())
    }

    @Test
    fun parsesFutureMultiFieldTagFormatAndStripsNullBytes() {
        assertEquals(123, NfcTagParser.parseIdFromText("123|extra_info|v2").getOrThrow())
        assertEquals(77, NfcTagParser.parseIdFromText("77\u0000\u0000\u0000").getOrThrow())
    }

    @Test
    fun rejectsOutOfRangeAndNonNumeric() {
        assertTrue(NfcTagParser.parseIdFromText("-1").isFailure)
        assertTrue(NfcTagParser.parseIdFromText("801").isFailure)
        assertTrue(NfcTagParser.parseIdFromText("abc").isFailure)
        assertTrue(NfcTagParser.parseIdFromText("   ").isFailure)
        assertTrue(NfcTagParser.parseIdFromText("\u0000\u0000").isFailure)
    }

    @Test
    fun decodesStandardRtdTextFromNfcTools() {
        // Status byte 0x02 (UTF-8, lang len 2) + "es" + "357"
        val payload = byteArrayOf(0x02) + "es357".toByteArray(StandardCharsets.UTF_8)
        val decoded = NfcTagParser.decodeRtdTextPayload(payload)
        assertEquals("357", decoded)
    }

    @Test
    fun handlesCorruptOrEmptyRtdPayloadSafely() {
        assertNull(NfcTagParser.decodeRtdTextPayload(byteArrayOf()))
        // langCodeLen = 10 > payload size
        assertNull(NfcTagParser.decodeRtdTextPayload(byteArrayOf(0x0A, 0x65, 0x6E)))
        // Oversized payload > MAX_RECORD_PAYLOAD_BYTES rejected
        val huge = ByteArray(NfcTagParser.MAX_RECORD_PAYLOAD_BYTES + 10) { 0x41 }
        huge[0] = 0x02
        assertNull(NfcTagParser.decodeRtdTextPayload(huge))
    }
}
