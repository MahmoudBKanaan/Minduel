package com.minduel.battle.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.ActorContextResolver;
import com.minduel.battle.application.AuthenticationFailureException;
import com.minduel.battle.application.BattleSnapshotResult;
import com.minduel.battle.application.GetBattleSnapshotUseCase;
import com.minduel.battle.application.ObjectForbiddenException;
import com.minduel.battle.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class BattleSnapshotGetBattleSnapshotApiTest {
    private static final UUID BATTLE_ID = UUID.fromString("0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35");
    private GetBattleSnapshotUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(GetBattleSnapshotUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new BattleSnapshotController(useCase, actors))
                .setControllerAdvice(new BattleApiExceptionHandler())
                .build();
    }

    @Test
    void returnsParticipantSpecificAuthoritativeSnapshotWithoutLiveStrikes() throws Exception {
        when(useCase.get(any(), any())).thenReturn(result());
        mvc.perform(get("/v1/battles/{battleId}/snapshot", BATTLE_ID).queryParam("afterSequence", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sequence").value(5))
                .andExpect(jsonPath("$.opponent.alias").value("SafeAlias"))
                .andExpect(content().string(not(containsString("strike"))));
    }

    @Test
    void rejectsInvalidTransportInput() throws Exception {
        mvc.perform(get("/v1/battles/not-a-uuid/snapshot")).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnauthenticatedActor() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(get("/v1/battles/{battleId}/snapshot", BATTLE_ID)).andExpect(status().isUnauthorized());
    }

    @Test
    void hidesForbiddenBattle() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(get("/v1/battles/{battleId}/snapshot", BATTLE_ID)).andExpect(status().isForbidden());
    }

    @Test
    void reportsStateConflict() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(get("/v1/battles/{battleId}/snapshot", BATTLE_ID)).andExpect(status().isConflict());
    }

    @Test
    void emitsSafeProblemResponse() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new RuntimeException("private opponent data"));
        mvc.perform(get("/v1/battles/{battleId}/snapshot", BATTLE_ID))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private opponent data"))));
    }

    private BattleSnapshotResult result() {
        return new BattleSnapshotResult(
                BATTLE_ID,
                BattleSnapshotResult.State.ACTIVE,
                5,
                OffsetDateTime.now().plusSeconds(30),
                new BattleSnapshotResult.ParticipantState(UUID.randomUUID(), true, true, false),
                new BattleSnapshotResult.SafeOpponent(UUID.randomUUID(), "SafeAlias", "avatar-1", true, true));
    }
}
