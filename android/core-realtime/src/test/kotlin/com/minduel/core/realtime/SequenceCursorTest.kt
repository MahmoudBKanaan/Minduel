package com.minduel.core.realtime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class SequenceCursorTest { @Test fun invariantHolds() { val cursor=SequenceCursor(4); assertTrue(cursor.acknowledge(5)); assertFalse(cursor.acknowledge(5)) } }

