package com.minduel.matchmaking.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.matchmaking.application.ActorContext;
import com.minduel.matchmaking.application.ActorContextResolver;
import com.minduel.matchmaking.application.AuthenticationFailureException;
import com.minduel.matchmaking.application.CancelQueueResult;
import com.minduel.matchmaking.application.CancelQueueUseCase;
import com.minduel.matchmaking.application.JoinCompetitionQueueUseCase;
import com.minduel.matchmaking.application.JoinRandomQueueUseCase;
import com.minduel.matchmaking.application.ObjectForbiddenException;
import com.minduel.matchmaking.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class QueueCancelQueueApiTest {
    private CancelQueueUseCase u;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        u = mock(CancelQueueUseCase.class);
        ActorContextResolver a = mock(ActorContextResolver.class);
        when(a.resolve(any())).thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "x"));
        mvc = MockMvcBuilders.standaloneSetup(new QueueController(
                        mock(JoinRandomQueueUseCase.class), mock(JoinCompetitionQueueUseCase.class), u, a))
                .setControllerAdvice(new QueueApiExceptionHandler())
                .build();
    }

    private MockHttpServletRequestBuilder r(String key) {
        return delete("/v1/queues/current").header("Idempotency-Key", key);
    }

    @Test
    void success() throws Exception {
        when(u.cancel(any(), any())).thenReturn(new CancelQueueResult(true, OffsetDateTime.now()));
        mvc.perform(r("cancel-current-queue-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelled").value(true));
    }

    @Test
    void validation() throws Exception {
        mvc.perform(r("short")).andExpect(status().isBadRequest());
    }

    @Test
    void unauth() throws Exception {
        when(u.cancel(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(r("cancel-current-queue-01")).andExpect(status().isUnauthorized());
    }

    @Test
    void forbidden() throws Exception {
        when(u.cancel(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(r("cancel-current-queue-01")).andExpect(status().isForbidden());
    }

    @Test
    void conflict() throws Exception {
        when(u.cancel(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(r("cancel-current-queue-01")).andExpect(status().isConflict());
    }

    @Test
    void safe() throws Exception {
        when(u.cancel(any(), any())).thenThrow(new RuntimeException("private queue"));
        mvc.perform(r("cancel-current-queue-01"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private queue"))));
    }
}
