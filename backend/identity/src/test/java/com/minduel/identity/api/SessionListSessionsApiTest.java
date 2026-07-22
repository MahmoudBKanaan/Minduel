package com.minduel.identity.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.ActorContextResolver;
import com.minduel.identity.application.AuthenticationFailureException;
import com.minduel.identity.application.ListSessionsResult;
import com.minduel.identity.application.ListSessionsUseCase;
import com.minduel.identity.application.ObjectForbiddenException;
import com.minduel.identity.application.StateConflictException;
import com.minduel.identity.application.TerminateSessionUseCase;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class SessionListSessionsApiTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c10");
    private ListSessionsUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(ListSessionsUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c11")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(
                        new SessionController(useCase, mock(TerminateSessionUseCase.class), contexts))
                .setControllerAdvice(new AuthenticationApiExceptionHandler())
                .build();
    }

    @Test
    void listsOnlySafeSessionContractFields() throws Exception {
        when(useCase.list(any(), any()))
                .thenReturn(new ListSessionsResult(List.of(new ListSessionsResult.Session(
                        UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c12"),
                        "Pixel",
                        Instant.parse("2026-07-18T10:00:00Z"),
                        Instant.parse("2026-07-18T11:00:00Z"),
                        true,
                        ListSessionsResult.RiskState.NORMAL))));
        mvc.perform(get("/v1/sessions"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.sessions[0].deviceName").value("Pixel"))
                .andExpect(jsonPath("$.sessions[0].current").value(true))
                .andExpect(jsonPath("$.sessions[0].riskState").value("NORMAL"));
    }

    @Test
    void mapsValidationFailure() throws Exception {
        when(useCase.list(any(), any())).thenThrow(new IllegalArgumentException("invalid query"));
        mvc.perform(get("/v1/sessions")).andExpect(status().isBadRequest());
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.list(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(get("/v1/sessions")).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.list(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(get("/v1/sessions")).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.list(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(get("/v1/sessions")).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.list(any(), any())).thenThrow(new RuntimeException("private device fingerprint"));
        mvc.perform(get("/v1/sessions"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("fingerprint"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }
}
