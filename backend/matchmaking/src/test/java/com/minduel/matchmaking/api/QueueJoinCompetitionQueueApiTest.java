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
import com.minduel.matchmaking.application.CancelQueueUseCase;
import com.minduel.matchmaking.application.JoinCompetitionQueueUseCase;
import com.minduel.matchmaking.application.JoinQueueResult;
import com.minduel.matchmaking.application.JoinRandomQueueUseCase;
import com.minduel.matchmaking.application.ObjectForbiddenException;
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

final class QueueJoinCompetitionQueueApiTest {
    private JoinCompetitionQueueUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        useCase = mock(JoinCompetitionQueueUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new QueueController(
                        mock(JoinRandomQueueUseCase.class), useCase, mock(CancelQueueUseCase.class), actors))
                .setControllerAdvice(new QueueApiExceptionHandler())
                .build();
    }

    private MockHttpServletRequestBuilder request() {
        return post("/v1/queues/competition")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "join-competition-01")
                .content(
                        "{\"competitionVersionId\":\"018f6f5e-7b2c-7a41-8f6a-9d49f2d81d10\",\"language\":\"en\",\"protocolVersion\":\"1\",\"microphoneReady\":true,\"networkClass\":\"HIGH\"}");
    }

    @Test
    void success() throws Exception {
        when(useCase.join(any(), any()))
                .thenReturn(new JoinQueueResult(UUID.randomUUID(), OffsetDateTime.now(), "competition:en"));
        mvc.perform(request())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"));
    }

    @Test
    void validation() throws Exception {
        mvc.perform(request().content("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.join(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request()).andExpect(status().isUnauthorized());
    }

    @Test
    void forbidden() throws Exception {
        when(useCase.join(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request()).andExpect(status().isForbidden());
    }

    @Test
    void conflict() throws Exception {
        when(useCase.join(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request()).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.join(any(), any())).thenThrow(new RuntimeException("private affinity"));
        mvc.perform(request())
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private affinity"))));
    }
}
