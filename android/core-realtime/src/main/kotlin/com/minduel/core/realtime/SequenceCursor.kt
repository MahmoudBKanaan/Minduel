package com.minduel.core.realtime
class SequenceCursor(initial: Long = 0) {
    var acknowledged: Long = initial; private set
    fun acknowledge(sequence: Long): Boolean { if (sequence <= acknowledged) return false; acknowledged=sequence; return true }
}
