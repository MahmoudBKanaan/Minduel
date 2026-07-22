package com.minduel.feature.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyBoundaryTest {
    @Test
    fun `leave for safety requires no opponent approval field`() {
        val fields = LeaveForSafetyCommand::class.java.declaredFields.map { it.name.lowercase() }

        assertFalse(fields.any { "opponent" in it || "approval" in it })
    }

    @Test
    fun `block receipt represents immediate future-match exclusion`() {
        val receipt = SafetyActionReceipt("command-1", accepted = true, blockEffectiveImmediately = true)

        assertTrue(receipt.blockEffectiveImmediately)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `unaccepted action cannot claim an effective block`() {
        SafetyActionReceipt("command-1", accepted = false, blockEffectiveImmediately = true)
    }

    @Test
    fun `commands carry idempotency identifiers`() {
        val block = BlockParticipantCommand("public-participant-1", "command-1")
        val leave = LeaveForSafetyCommand("battle-1", "command-2")

        assertEquals("command-1", block.clientCommandId)
        assertEquals("command-2", leave.clientCommandId)
    }
}
