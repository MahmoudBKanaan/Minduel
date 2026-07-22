package com.minduel.assessment.api;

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

import com.minduel.assessment.application.ActorContext;
import com.minduel.assessment.application.ActorContextResolver;
import com.minduel.assessment.application.AuthenticationFailureException;
import com.minduel.assessment.application.GetAffinitySummaryResult;
import com.minduel.assessment.application.GetAffinitySummaryUseCase;
import com.minduel.assessment.application.ObjectForbiddenException;
import com.minduel.assessment.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class AffinityGetAffinitySummaryApiTest {
    private static final UUID VECTOR_VERSION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cf1");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cf2");
    private GetAffinitySummaryUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(GetAffinitySummaryUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cf3")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new AffinityController(useCase, contexts))
                .setControllerAdvice(new AssessmentApiExceptionHandler())
                .build();
    }

    @Test
    void returnsBroadNonDiagnosticOwnedSummary() throws Exception {
        when(useCase.get(any(), any()))
                .thenReturn(new GetAffinitySummaryResult(
                        VECTOR_VERSION_ID,
                        List.of(new GetAffinitySummaryResult.SummarySection(
                                "SOCIAL_STYLE", "Social style", "Broad affinity description")),
                        GetAffinitySummaryResult.ConfidenceBand.HIGH,
                        "This is not a diagnosis.",
                        true,
                        OffsetDateTime.parse("2026-08-18T10:00:00Z")));
        mvc.perform(summaryRequest("en"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.confidenceBand").value("HIGH"))
                .andExpect(jsonPath("$.summarySections[0].id").value("SOCIAL_STYLE"))
                .andExpect(jsonPath("$.dimensions").doesNotExist());
    }

    @Test
    void rejectsUnsupportedLanguage() throws Exception {
        mvc.perform(summaryRequest("fr")).andExpect(status().isBadRequest());
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(summaryRequest("en")).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(summaryRequest("en")).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(summaryRequest("en")).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new RuntimeException("private vector dimensions"));
        mvc.perform(summaryRequest("en"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private vector dimensions"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder summaryRequest(
            String language) {
        return get("/v1/affinity/summary")
                .queryParam("language", language)
                .header("X-Correlation-Id", CORRELATION_ID.toString());
    }
}
