package com.minduel.matchmaking.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.matchmaking.application.ActorContext;
import com.minduel.matchmaking.application.ActorContextResolver;
import com.minduel.matchmaking.application.AuthenticationFailureException;
import com.minduel.matchmaking.application.ObjectForbiddenException;
import com.minduel.matchmaking.application.RespondToMatchResult;
import com.minduel.matchmaking.application.RespondToMatchUseCase;
import com.minduel.matchmaking.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class MatchAcceptMatchApiTest {
    private static final UUID MATCH_ID = UUID.fromString("0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35");
    private RespondToMatchUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(RespondToMatchUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new MatchController(useCase, actors))
                .setControllerAdvice(new QueueApiExceptionHandler())
                .build();
    }

    private MockHttpServletRequestBuilder request(String body) {
        return post("/v1/matches/{matchId}/accept", MATCH_ID)
                .header("Idempotency-Key", "accept-match-key-01")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    @Test
    void returnsAcceptedMatchAndBattle() throws Exception {
        UUID battleId = UUID.randomUUID();
        when(useCase.respond(any(), any()))
                .thenReturn(new RespondToMatchResult(
                        MATCH_ID,
                        RespondToMatchResult.State.ACCEPTED,
                        OffsetDateTime.now().plusSeconds(30),
                        battleId));
        mvc.perform(request("{\"decision\":\"ACCEPT\",\"expectedLeaseVersion\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ACCEPTED"))
                .andExpect(jsonPath("$.battleId").value(battleId.toString()));
    }

    @Test
    void rejectsInvalidRequest() throws Exception {
        mvc.perform(request("{\"decision\":\"ACCEPT\",\"expectedLeaseVersion\":-1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnauthenticatedActor() throws Exception {
        when(useCase.respond(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request("{\"decision\":\"ACCEPT\",\"expectedLeaseVersion\":0}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void hidesForbiddenMatch() throws Exception {
        when(useCase.respond(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request("{\"decision\":\"DECLINE\",\"expectedLeaseVersion\":0}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void reportsLeaseStateConflict() throws Exception {
        when(useCase.respond(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request("{\"decision\":\"ACCEPT\",\"expectedLeaseVersion\":0}"))
                .andExpect(status().isConflict());
    }

    @Test
    void emitsSafeProblemWithoutPrivateDetail() throws Exception {
        when(useCase.respond(any(), any())).thenThrow(new RuntimeException("private match data"));
        mvc.perform(request("{\"decision\":\"ACCEPT\",\"expectedLeaseVersion\":0}"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private match data"))));
    }
}
