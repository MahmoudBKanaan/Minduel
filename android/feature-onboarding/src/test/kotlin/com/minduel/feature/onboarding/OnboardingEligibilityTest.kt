package com.minduel.feature.onboarding
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class OnboardingEligibilityTest{@Test fun invariantHolds(){assertFalse(OnboardingEligibility(17,true).mayEnterLiveInteraction);assertTrue(OnboardingEligibility(18,true).mayEnterLiveInteraction)}}

