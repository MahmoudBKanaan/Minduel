package com.minduel.core.realtime

public class SequenceCursor(initial: Long = 0) {
    public var acknowledged: Long = initial
        private set

    public fun acknowledge(sequence: Long): Boolean {
        if (sequence <= acknowledged) return false
        acknowledged = sequence
        return true
    }
}
