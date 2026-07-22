package com.minduel.feature.assessment
import org.junit.Assert.assertEquals
import org.junit.Test
class AssessmentAnswersTest{@Test fun invariantHolds(){assertEquals(100,AssessmentAnswers("ACP-1",List(100){true}).answers.size)}}

