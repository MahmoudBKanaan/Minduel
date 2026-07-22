package com.minduel.identity.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.ActorContextResolver;
import com.minduel.identity.application.AuthenticationFailureException;
import com.minduel.identity.application.DeleteSessionResult;
import com.minduel.identity.application.ListSessionsUseCase;
import com.minduel.identity.application.ObjectForbiddenException;
import com.minduel.identity.application.StateConflictException;
import com.minduel.identity.application.TerminateSessionUseCase;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class SessionDeleteSessionApiTest {
    private static final UUID SESSION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c20");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c21");
    private static final String IDEMPOTENCY_KEY = "delete-session-key-01";
    private TerminateSessionUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(TerminateSessionUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c22")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new SessionController(mock(ListSessionsUseCase.class), useCase, contexts))
                .setControllerAdvice(new AuthenticationApiExceptionHandler())
                .build();
    }

    @Test
    void terminatesOwnedSession() throws Exception {
        when(useCase.terminate(any(), any())).thenReturn(new DeleteSessionResult(true));
        mvc.perform(deleteSession(SESSION_ID.toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.terminated").value(true));
    }

    @Test
    void rejectsInvalidSessionIdentifier() throws Exception {
        mvc.perform(deleteSession("not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.terminate(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(deleteSession(SESSION_ID.toString())).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.terminate(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(deleteSession(SESSION_ID.toString())).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.terminate(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(deleteSession(SESSION_ID.toString())).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.terminate(any(), any())).thenThrow(new RuntimeException("private session token"));
        mvc.perform(deleteSession(SESSION_ID.toString()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private session token"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder deleteSession(
            String sessionId) {
        return delete("/v1/sessions/{sessionId}", sessionId)
                .header("Idempotency-Key", IDEMPOTENCY_KEY)
                .header("X-Correlation-Id", CORRELATION_ID.toString());
    }
}
