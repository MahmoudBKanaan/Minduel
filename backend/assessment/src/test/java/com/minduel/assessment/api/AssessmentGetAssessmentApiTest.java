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
import com.minduel.assessment.application.CompleteAssessmentUseCase;
import com.minduel.assessment.application.GetAssessmentResult;
import com.minduel.assessment.application.GetCurrentAssessmentUseCase;
import com.minduel.assessment.application.ObjectForbiddenException;
import com.minduel.assessment.application.SaveAssessmentResponseUseCase;
import com.minduel.assessment.application.StateConflictException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class AssessmentGetAssessmentApiTest {
    private static final UUID VERSION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cc1");
    private static final UUID ITEM_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cc2");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cc3");
    private GetCurrentAssessmentUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(GetCurrentAssessmentUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cc4")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new AssessmentController(
                        useCase,
                        mock(SaveAssessmentResponseUseCase.class),
                        mock(CompleteAssessmentUseCase.class),
                        contexts))
                .setControllerAdvice(new AssessmentApiExceptionHandler())
                .build();
    }

    @Test
    void returnsLocalizedAssessmentWithoutWeights() throws Exception {
        when(useCase.get(any(), any()))
                .thenReturn(new GetAssessmentResult(
                        VERSION_ID,
                        100,
                        new GetAssessmentResult.Progress(1, 2, false),
                        List.of(new GetAssessmentResult.Item(ITEM_ID, 1, "Wording", "Option A", "Option B"))));
        mvc.perform(assessmentRequest("en"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.totalItems").value(100))
                .andExpect(jsonPath("$.items[0].optionA").value("Option A"))
                .andExpect(jsonPath("$.items[0].weight").doesNotExist());
    }

    @Test
    void rejectsUnsupportedLanguage() throws Exception {
        mvc.perform(assessmentRequest("fr")).andExpect(status().isBadRequest());
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(assessmentRequest("en")).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(assessmentRequest("en")).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(assessmentRequest("en")).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new RuntimeException("private vector weight"));
        mvc.perform(assessmentRequest("en"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private vector weight"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder assessmentRequest(
            String language) {
        return get("/v1/assessment/current")
                .queryParam("language", language)
                .header("X-Correlation-Id", CORRELATION_ID.toString());
    }
}
