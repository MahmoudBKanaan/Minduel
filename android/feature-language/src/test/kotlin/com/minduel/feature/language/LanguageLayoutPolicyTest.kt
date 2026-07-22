package com.minduel.feature.language
import org.junit.Assert.assertEquals
import org.junit.Test
class LanguageLayoutPolicyTest{@Test fun invariantHolds(){assertEquals(ContentDirection.RTL,LanguageLayoutPolicy.direction(ContentLanguage.ARABIC))}}

