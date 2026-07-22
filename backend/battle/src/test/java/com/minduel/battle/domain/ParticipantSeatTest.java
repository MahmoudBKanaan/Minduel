package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class ParticipantSeatTest {

    @Test
    void definesSeatsAAndB() {
        assertEquals(2, ParticipantSeat.values().length);
        assertEquals(ParticipantSeat.A, ParticipantSeat.valueOf("A"));
        assertEquals(ParticipantSeat.B, ParticipantSeat.valueOf("B"));
    }

    @Test
    void opponentIsSymmetric() {
        assertEquals(ParticipantSeat.B, ParticipantSeat.A.opponent());
        assertEquals(ParticipantSeat.A, ParticipantSeat.B.opponent());
        assertEquals(ParticipantSeat.A, ParticipantSeat.A.opponent().opponent());
    }

    @Test
    void oddRoundsSeatAFirstEvenRoundsSeatBFirst() {
        for (int round = 1; round <= 10; round++) {
            if (round % 2 == 1) {
                assertEquals(ParticipantSeat.A, ParticipantSeat.firstSpeakerForRound(round));
                assertEquals(ParticipantSeat.B, ParticipantSeat.secondSpeakerForRound(round));
                assertTrue(ParticipantSeat.isOddRound(round));
                assertTrue(ParticipantSeat.A.isFirstSpeaker(round));
                assertTrue(ParticipantSeat.B.isSecondSpeaker(round));
            } else {
                assertEquals(ParticipantSeat.B, ParticipantSeat.firstSpeakerForRound(round));
                assertEquals(ParticipantSeat.A, ParticipantSeat.secondSpeakerForRound(round));
                assertTrue(ParticipantSeat.isEvenRound(round));
                assertTrue(ParticipantSeat.B.isFirstSpeaker(round));
                assertTrue(ParticipantSeat.A.isSecondSpeaker(round));
            }
        }
    }

    @Test
    void rejectsOutOfRangeRounds() {
        assertThrows(IllegalArgumentException.class, () -> ParticipantSeat.firstSpeakerForRound(0));
        assertThrows(IllegalArgumentException.class, () -> ParticipantSeat.firstSpeakerForRound(11));
        assertThrows(IllegalArgumentException.class, () -> ParticipantSeat.isOddRound(-1));
    }

    @Test
    void parseSeat() {
        assertEquals(ParticipantSeat.A, ParticipantSeat.parse("a"));
        assertEquals(ParticipantSeat.B, ParticipantSeat.parse(" B "));
        assertThrows(IllegalArgumentException.class, () -> ParticipantSeat.parse("C"));
    }
}
