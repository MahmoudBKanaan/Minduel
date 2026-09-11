package com.minduel.feature.assessment
import org.junit.Assert.assertEquals
import org.junit.Test
class AssessmentAnswersTest{@Test fun invariantHolds(){assertEquals(128,AssessmentAnswers("ACP-2",List(128){true}).answers.size)}}
