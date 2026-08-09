package com.minduel.core.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

public class MediaPolicyTest {
    @Test
    public fun audioProcessingAndPrivacyInvariantsHold() {
        assertTrue(MediaPolicy.AudioOnly)
        assertTrue(MediaPolicy.OpusMono)
        assertTrue(MediaPolicy.EchoCancellation)
        assertTrue(MediaPolicy.NoiseSuppression)
        assertTrue(MediaPolicy.AutomaticGainControl)
        assertFalse(MediaPolicy.RecordingAllowed)
        assertFalse(MediaPolicy.EgressAllowed)
        assertFalse(MediaPolicy.IngressAllowed)
        assertFalse(MediaPolicy.TranscriptionAllowed)
    }
}
