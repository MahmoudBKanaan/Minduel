package com.minduel.core.media

@Suppress("PropertyName") // Public policy vocabulary intentionally mirrors the knowledge-base names.
public data object MediaPolicy {
    public const val AudioOnly: Boolean = true
    public const val OpusMono: Boolean = true
    public const val EchoCancellation: Boolean = true
    public const val NoiseSuppression: Boolean = true
    public const val AutomaticGainControl: Boolean = true
    public const val RecordingAllowed: Boolean = false
    public const val EgressAllowed: Boolean = false
    public const val IngressAllowed: Boolean = false
    public const val TranscriptionAllowed: Boolean = false
}
