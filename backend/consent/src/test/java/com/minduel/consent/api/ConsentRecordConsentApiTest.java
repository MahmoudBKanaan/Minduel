package com.minduel.consent.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.consent.application.ActorContext;
import com.minduel.consent.application.ActorContextResolver;
import com.minduel.consent.application.AuthenticationFailureException;
import com.minduel.consent.application.ObjectForbiddenException;
import com.minduel.consent.application.RecordConsentCommand;
import com.minduel.consent.application.RecordConsentResult;
import com.minduel.consent.application.RecordConsentUseCase;
import com.minduel.consent.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class ConsentRecordConsentApiTest {
    private static final UUID CONSENT_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c60");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c61");
    private RecordConsentUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(RecordConsentUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c62")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new ConsentController(useCase, contexts))
                .setControllerAdvice(new PolicyApiExceptionHandler())
                .build();
    }

    @Test
    void recordsConsent() throws Exception {
        when(useCase.record(any(), any()))
                .thenReturn(new RecordConsentResult(
                        CONSENT_ID,
                        "OPTIONAL_ANALYTICS",
                        RecordConsentCommand.Decision.ACCEPT,
                        OffsetDateTime.parse("2026-07-18T10:00:00Z")));
        mvc.perform(validRequest())
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.consentId").value(CONSENT_ID.toString()))
                .andExpect(jsonPath("$.decision").value("ACCEPT"));
    }

    @Test
    void rejectsInvalidRequest() throws Exception {
        mvc.perform(validRequest().content("""
                {"consentType":"bad","policyVersion":"","decision":"ACCEPT",
                 "language":"en","evidenceContext":"settings/privacy"}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.record(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(validRequest()).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.record(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(validRequest()).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.record(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(validRequest()).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.record(any(), any())).thenThrow(new RuntimeException("private consent evidence"));
        mvc.perform(validRequest())
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private consent evidence"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static MockHttpServletRequestBuilder validRequest() {
        return post("/v1/consents")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "record-consent-key-01")
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content("""
                        {"consentType":"OPTIONAL_ANALYTICS","policyVersion":"1.0","decision":"ACCEPT",
                         "language":"en","evidenceContext":"settings/privacy"}
                        """);
    }
}
