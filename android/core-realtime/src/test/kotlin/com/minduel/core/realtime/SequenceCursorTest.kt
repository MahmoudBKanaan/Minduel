package com.minduel.core.realtime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class SequenceCursorTest {
    @Test fun invariantHolds() { val cursor=SequenceCursor(4); assertTrue(cursor.acknowledge(5)); assertFalse(cursor.acknowledge(5)) }

    @Test(expected = IllegalArgumentException::class)
    fun `authoritative restoration cannot move cursor backwards`() {
        SequenceCursor(8).restore(7)
    }

    @Test fun `restored cursor suppresses duplicate event`() {
        val cursor = SequenceCursor()
        cursor.restore(11)
        assertFalse(cursor.acknowledge(11))
        assertTrue(cursor.acknowledge(12))
    }
}
