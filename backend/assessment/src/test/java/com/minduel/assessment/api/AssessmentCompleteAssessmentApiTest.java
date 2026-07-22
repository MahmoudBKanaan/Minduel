package com.minduel.assessment.api;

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

import com.minduel.assessment.application.ActorContext;
import com.minduel.assessment.application.ActorContextResolver;
import com.minduel.assessment.application.AuthenticationFailureException;
import com.minduel.assessment.application.CompleteAssessmentResult;
import com.minduel.assessment.application.CompleteAssessmentUseCase;
import com.minduel.assessment.application.GetCurrentAssessmentUseCase;
import com.minduel.assessment.application.ObjectForbiddenException;
import com.minduel.assessment.application.SaveAssessmentResponseUseCase;
import com.minduel.assessment.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class AssessmentCompleteAssessmentApiTest {
    private static final UUID VECTOR_VERSION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81ce1");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81ce2");
    private CompleteAssessmentUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(CompleteAssessmentUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81ce3")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new AssessmentController(
                        mock(GetCurrentAssessmentUseCase.class),
                        mock(SaveAssessmentResponseUseCase.class),
                        useCase,
                        contexts))
                .setControllerAdvice(new AssessmentApiExceptionHandler())
                .build();
    }

    @Test
    void completesAssessmentWithVersionedNonDiagnosticOutcome() throws Exception {
        when(useCase.complete(any(), any()))
                .thenReturn(new CompleteAssessmentResult(
                        VECTOR_VERSION_ID,
                        CompleteAssessmentResult.QualityState.VALID,
                        OffsetDateTime.parse("2026-07-18T10:00:00Z"),
                        true));
        mvc.perform(validRequest())
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.vectorVersionId").value(VECTOR_VERSION_ID.toString()))
                .andExpect(jsonPath("$.qualityState").value("VALID"))
                .andExpect(jsonPath("$.matchingEligible").value(true));
    }

    @Test
    void rejectsInvalidRequest() throws Exception {
        mvc.perform(validRequest().content("{\"assessmentVersionId\":null,\"expectedRevision\":-1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.complete(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(validRequest()).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.complete(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(validRequest()).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.complete(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(validRequest()).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.complete(any(), any())).thenThrow(new RuntimeException("private vector values"));
        mvc.perform(validRequest())
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private vector values"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static MockHttpServletRequestBuilder validRequest() {
        return post("/v1/assessment/complete")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "complete-assessment-key-01")
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content("""
                        {"assessmentVersionId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81ce4",
                         "expectedRevision":100}
                        """);
    }
}
