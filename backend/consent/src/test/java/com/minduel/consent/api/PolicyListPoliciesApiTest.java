package com.minduel.consent.api;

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

import com.minduel.consent.application.ActorContext;
import com.minduel.consent.application.ActorContextResolver;
import com.minduel.consent.application.AuthenticationFailureException;
import com.minduel.consent.application.ListActivePoliciesUseCase;
import com.minduel.consent.application.ListPoliciesResult;
import com.minduel.consent.application.ObjectForbiddenException;
import com.minduel.consent.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class PolicyListPoliciesApiTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c30");
    private ListActivePoliciesUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(ListActivePoliciesUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c31")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new PolicyController(useCase, contexts))
                .setControllerAdvice(new PolicyApiExceptionHandler())
                .build();
    }

    @Test
    void listsActivePoliciesInRequestedLanguage() throws Exception {
        when(useCase.list(any(), any()))
                .thenReturn(new ListPoliciesResult(List.of(new ListPoliciesResult.Policy(
                        ListPoliciesResult.Type.TERMS,
                        "2026-07-18",
                        "Terms",
                        "Policy body",
                        true,
                        OffsetDateTime.parse("2026-07-18T10:00:00Z"),
                        "a".repeat(64)))));
        mvc.perform(policyRequest("en"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.policies[0].type").value("TERMS"))
                .andExpect(jsonPath("$.policies[0].mandatory").value(true))
                .andExpect(jsonPath("$.policies[0].hash").value("a".repeat(64)));
    }

    @Test
    void rejectsUnsupportedLanguage() throws Exception {
        mvc.perform(policyRequest("fr"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.list(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(policyRequest("ar")).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.list(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(policyRequest("en")).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.list(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(policyRequest("en")).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.list(any(), any())).thenThrow(new RuntimeException("private policy draft"));
        mvc.perform(policyRequest("en"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private policy draft"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder policyRequest(
            String language) {
        return get("/v1/policies")
                .queryParam("language", language)
                .header("X-Correlation-Id", CORRELATION_ID.toString());
    }
}
