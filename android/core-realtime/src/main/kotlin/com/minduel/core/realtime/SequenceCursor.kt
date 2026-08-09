package com.minduel.core.realtime

public class SequenceCursor(
    initial: Long = -1,
) {
    public var acknowledged: Long = initial
        private set

    public fun acknowledge(sequence: Long): Boolean {
        if (sequence <= acknowledged) return false
        acknowledged = sequence
        return true
    }

    public fun restore(sequence: Long) {
        require(sequence >= acknowledged) { "A recovered cursor cannot move backwards" }
        acknowledged = sequence
    }
}
