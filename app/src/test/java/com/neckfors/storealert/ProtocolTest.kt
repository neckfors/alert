package com.neckfors.storealert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {
    @Test fun everyMessageRoundTrips() = Msg.entries.forEach { assertEquals(it, Msg.parse(it.sms)) }

    @Test fun ordinaryTextsAreIgnored() {
        assertNull(Msg.parse("come now"))
        assertNull(Msg.parse("#SA2 is a code"))
    }

    @Test fun numbersMatchAcrossFormats() {
        assertTrue(samePhone("070-123 45 67", "+46701234567"))
        assertTrue(samePhone("5554", "5554"))
        assertFalse(samePhone("070-123 45 67", "+46701234568"))
        assertFalse(samePhone("", ""))
    }
}
