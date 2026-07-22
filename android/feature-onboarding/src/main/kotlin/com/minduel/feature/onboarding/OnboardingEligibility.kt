package com.minduel.feature.onboarding
data class OnboardingEligibility(val declaredAge:Int,val acceptedPolicies:Boolean){val mayEnterLiveInteraction get()=declaredAge>=MinimumAge&&acceptedPolicies;companion object{const val MinimumAge=18}}
