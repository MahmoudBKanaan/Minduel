package com.minduel.core.media
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class MediaPolicyTest { @Test fun invariantHolds() { assertTrue(MediaPolicy.AudioOnly); assertFalse(MediaPolicy.RecordingAllowed); assertFalse(MediaPolicy.EgressAllowed) } }

