package com.minduel.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class GlobalRestProblemAdviceTest {
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new GlobalRestProblemAdvice())
                .build();
    }

    @Test
    void redactsUnhandledFailureDetailsAndStackTraces() throws Exception {
        mvc.perform(get("/problem-probe/failure"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.retryable").value(true))
                .andExpect(content()
                        .string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("password=hunter2"))))
                .andExpect(content()
                        .string(org.hamcrest.Matchers.not(
                                org.hamcrest.Matchers.containsString("IllegalStateException"))))
                .andExpect(content()
                        .string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("stackTrace"))));
    }

    @Test
    void mapsFrameworkValidationToStableCode() throws Exception {
        mvc.perform(get("/problem-probe/number").param("value", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.retryable").value(false));
    }

    @RestController
    static class ProbeController {
        @GetMapping("/problem-probe/assessment-required")
        void assessmentRequired() {
            throw new com.minduel.matchmaking.application.QueueDeniedException(
                    com.minduel.matchmaking.domain.QueueEligibility.denied(
                            com.minduel.matchmaking.domain.QueueEligibility.DenialReason.ASSESSMENT_REQUIRED));
        }
        @GetMapping("/problem-probe/failure")
        String failure() {
            throw new IllegalStateException("password=hunter2 token=secret stack trace");
        }

        @GetMapping("/problem-probe/number")
        int number(@RequestParam int value) {
            return value;
        }
    }

    @Test
    void missingPreGameSectionIsAnActionableDenialRatherThanAnInternalError() throws Exception {
        mvc.perform(get("/problem-probe/assessment-required"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSESSMENT_REQUIRED"))
                .andExpect(jsonPath("$.retryable").value(false));
    }
}
