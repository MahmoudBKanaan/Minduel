package com.minduel.core.model
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
class IdentifiersTest {
 @Test fun identifierRoundTripIsCanonical(){val raw="123e4567-e89b-12d3-a456-426614174000";assertEquals(raw,AccountId.parse(raw).toString());assertEquals(raw,BattleId.parse(raw).toString())}
 @Test fun languagesAreExact(){assertEquals(listOf("en","ar"),ContentLanguage.entries.map{it.wireName});assertThrows(IllegalArgumentException::class.java){ContentLanguage.fromWireName("en-US")}}
}

