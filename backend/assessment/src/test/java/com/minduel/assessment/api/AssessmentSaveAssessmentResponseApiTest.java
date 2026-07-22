package com.minduel.assessment.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.assessment.application.ActorContext;
import com.minduel.assessment.application.ActorContextResolver;
import com.minduel.assessment.application.AuthenticationFailureException;
import com.minduel.assessment.application.CompleteAssessmentUseCase;
import com.minduel.assessment.application.GetCurrentAssessmentUseCase;
import com.minduel.assessment.application.ObjectForbiddenException;
import com.minduel.assessment.application.SaveAssessmentResponseResult;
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

final class AssessmentSaveAssessmentResponseApiTest {
    private static final UUID ITEM_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cd1");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cd2");
    private SaveAssessmentResponseUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(SaveAssessmentResponseUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cd3")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new AssessmentController(
                        mock(GetCurrentAssessmentUseCase.class),
                        useCase,
                        mock(CompleteAssessmentUseCase.class),
                        contexts))
                .setControllerAdvice(new AssessmentApiExceptionHandler())
                .build();
    }

    @Test
    void savesBinaryResponseAndReturnsAuthoritativeProgress() throws Exception {
        when(useCase.save(any(), any()))
                .thenReturn(new SaveAssessmentResponseResult(
                        ITEM_ID,
                        1,
                        OffsetDateTime.parse("2026-07-18T10:00:00Z"),
                        3,
                        new SaveAssessmentResponseResult.Progress(1, 2, false)));
        mvc.perform(validRequest(ITEM_ID.toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.answer").value(1))
                .andExpect(jsonPath("$.serverRevision").value(3));
    }

    @Test
    void rejectsInvalidResponse() throws Exception {
        mvc.perform(validRequest(ITEM_ID.toString()).content("""
                {"assessmentVersionId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81cd4",
                 "answer":0,"clientRevision":-1}
                """)).andExpect(status().isBadRequest());
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.save(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(validRequest(ITEM_ID.toString())).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.save(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(validRequest(ITEM_ID.toString())).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.save(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(validRequest(ITEM_ID.toString())).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.save(any(), any())).thenThrow(new RuntimeException("private assessment weight"));
        mvc.perform(validRequest(ITEM_ID.toString()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private assessment weight"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static MockHttpServletRequestBuilder validRequest(String itemId) {
        return put("/v1/assessment/responses/{itemId}", itemId)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "save-response-key-01")
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content("""
                        {"assessmentVersionId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81cd4",
                         "answer":1,"clientRevision":2}
                        """);
    }
}
