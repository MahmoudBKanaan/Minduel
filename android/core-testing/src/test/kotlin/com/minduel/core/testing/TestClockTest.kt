package com.minduel.core.testing
import org.junit.Assert.assertEquals
import org.junit.Test
class TestClockTest{@Test fun invariantHolds(){val c=TestClock(10);c.advanceBy(5);assertEquals(15,c.epochMillis)}}

