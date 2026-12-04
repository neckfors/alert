package com.neckfors.storealert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {
    @Test fun messagesRoundTrip() = Kind.entries.forEach {
        val w = Wire(it, "ab12", "Anna", "COME NOW: really", Pos(59.3293, 18.0686, 12), 64, 4)
        assertEquals(w, Wire.parse(w.encode()))
    }

    @Test fun messagesWithoutPositionRoundTrip() {
        val w = Wire(Kind.COMING, "ab12", "Erik", "I'm coming.")
        assertEquals("Erik: I'm coming. #AL;Y;ab12", w.encode())
        assertEquals(w, Wire.parse(w.encode()))
    }

    @Test fun ordinaryTextsAreIgnored() {
        assertNull(Wire.parse("come now"))
        assertNull(Wire.parse("#AL;?;ab"))
        assertNull(Wire.parse("#AL;A"))
    }

    @Test fun cancelMarkerSeparatesForced() = repeat(200) {
        val id = newId()
        assertTrue(CancelMarker.isForced(id, CancelMarker.make(id, true)))
        assertFalse(CancelMarker.isForced(id, CancelMarker.make(id, false)))
    }

    @Test fun codes() {
        val real = Codes.hash("1234", "s")
        val help = Codes.hash("9999", "s")
        assertEquals(CodeResult.REAL, Codes.check("1234", "s", real, help))
        assertEquals(CodeResult.HELP, Codes.check("9999", "s", real, help))
        assertEquals(CodeResult.WRONG, Codes.check("0000", "s", real, help))
    }

    @Test fun intervals() {
        assertEquals(4, effectiveInterval(4, 3, false))
        assertEquals(12, effectiveInterval(2, 5, true))
        assertEquals(10 * 60_000L, lostAfterMillis(4))
        assertEquals(20 * 60_000L, lostAfterMillis(8))
    }

    @Test fun numbersMatchAcrossFormats() {
        assertTrue(samePhone("070-123 45 67", "+46701234567"))
        assertTrue(samePhone("5554", "5554"))
        assertFalse(samePhone("070-123 45 67", "+46701234568"))
        assertFalse(samePhone("", ""))
    }
}
