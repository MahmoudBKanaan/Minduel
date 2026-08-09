package com.minduel.battle.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.ActorContextResolver;
import com.minduel.battle.application.AuthenticationFailureException;
import com.minduel.battle.application.IssueMediaGrantUseCase;
import com.minduel.battle.application.MediaGrantResult;
import com.minduel.battle.application.ObjectForbiddenException;
import com.minduel.battle.application.StateConflictException;
import com.minduel.battle.testutil.TestE2eeClient;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class MediaGrantGetMediaGrantApiTest {
    private static final UUID BATTLE_ID = UUID.fromString("0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35");
    private IssueMediaGrantUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(IssueMediaGrantUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new MediaGrantController(useCase, actors))
                .setControllerAdvice(new BattleApiExceptionHandler())
                .build();
    }

    private MockHttpServletRequestBuilder request(String body) {
        return post("/v1/battles/{battleId}/media-grant", BATTLE_ID)
                .header("Idempotency-Key", "media-grant-key-01")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private String validBody() {
        return "{\"participantSessionId\":\"" + UUID.randomUUID()
                + "\",\"clientProtocolVersion\":\"1\",\"e2eePublicKey\":\""
                + TestE2eeClient.publicKeyOnce()
                + "\"}";
    }

    @Test
    void returnsShortLivedEncryptedMediaGrant() throws Exception {
        when(useCase.issue(any(), any()))
                .thenReturn(new MediaGrantResult(
                        URI.create("wss://media.invalid"),
                        "battle-room",
                        "token",
                        OffsetDateTime.now().plusMinutes(1),
                        "envelope",
                        List.of(new MediaGrantResult.IceServer(
                                List.of(URI.create("turns:turn.invalid")), "user", "secret"))));
        mvc.perform(request(validBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomName").value("battle-room"));
    }

    @Test
    void rejectsInvalidTransportInput() throws Exception {
        mvc.perform(request("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnauthenticatedActor() throws Exception {
        when(useCase.issue(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request(validBody())).andExpect(status().isUnauthorized());
    }

    @Test
    void hidesForbiddenBattle() throws Exception {
        when(useCase.issue(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request(validBody())).andExpect(status().isForbidden());
    }

    @Test
    void reportsStateConflict() throws Exception {
        when(useCase.issue(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request(validBody())).andExpect(status().isConflict());
    }

    @Test
    void emitsSafeProblemResponse() throws Exception {
        when(useCase.issue(any(), any())).thenThrow(new RuntimeException("private media token"));
        mvc.perform(request(validBody()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private media token"))));
    }
}
