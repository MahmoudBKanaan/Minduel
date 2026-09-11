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

final class QueueJoinRandomQueueApiTest {
    private JoinRandomQueueUseCase u;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        u = mock(JoinRandomQueueUseCase.class);
        ActorContextResolver a = mock(ActorContextResolver.class);
        when(a.resolve(any())).thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "x"));
        mvc = MockMvcBuilders.standaloneSetup(new QueueController(
                        u, mock(JoinCompetitionQueueUseCase.class), mock(CancelQueueUseCase.class), a))
                .setControllerAdvice(new QueueApiExceptionHandler())
                .build();
    }

    private MockHttpServletRequestBuilder r() {
        return post("/v1/queues/random")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "join-random-queue-01")
                .content(
                        "{\"language\":\"en\",\"protocolVersion\":\"1\",\"contentBoundaries\":[],\"microphoneReady\":true,\"networkClass\":\"HIGH\"}");
    }

    @Test
    void success() throws Exception {
        when(u.join(any(), any())).thenReturn(new JoinQueueResult(UUID.randomUUID(), OffsetDateTime.now(), "en:v1"));
        mvc.perform(r())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"));
    }

    @Test
    void validation() throws Exception {
        mvc.perform(r().content("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void unauth() throws Exception {
        when(u.join(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(r()).andExpect(status().isUnauthorized());
    }

    @Test
    void forbidden() throws Exception {
        when(u.join(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(r()).andExpect(status().isForbidden());
    }

    @Test
    void conflict() throws Exception {
        when(u.join(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(r()).andExpect(status().isConflict());
    }

    @Test
    void safe() throws Exception {
        when(u.join(any(), any())).thenThrow(new RuntimeException("private vector"));
        mvc.perform(r())
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private vector"))));
    }
}
