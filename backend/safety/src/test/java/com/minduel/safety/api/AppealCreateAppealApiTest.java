package com.minduel.safety.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.ActorContextResolver;
import com.minduel.safety.application.AuthenticationFailureException;
import com.minduel.safety.application.CreateAppealResult;
import com.minduel.safety.application.CreateAppealUseCase;
import com.minduel.safety.application.ObjectForbiddenException;
import com.minduel.safety.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class AppealCreateAppealApiTest {
    private CreateAppealUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(CreateAppealUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new AppealController(useCase, actors))
                .setControllerAdvice(new SafetyApiExceptionHandler())
                .build();
    }

    private MockHttpServletRequestBuilder request(String body) {
        return post("/v1/appeals")
                .header("Idempotency-Key", "create-appeal-key-01")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private String valid() {
        return "{\"moderationActionId\":\"" + UUID.randomUUID() + "\",\"statement\":\"Please review this action.\"}";
    }

    @Test
    void success() throws Exception {
        when(useCase.create(any(), any()))
                .thenReturn(new CreateAppealResult(
                        UUID.randomUUID(), CreateAppealResult.Status.SUBMITTED, OffsetDateTime.now()));
        mvc.perform(request(valid()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    @Test
    void validationFailure() throws Exception {
        mvc.perform(request("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.create(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request(valid())).andExpect(status().isUnauthorized());
    }

    @Test
    void objectForbidden() throws Exception {
        when(useCase.create(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request(valid())).andExpect(status().isForbidden());
    }

    @Test
    void stateConflict() throws Exception {
        when(useCase.create(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request(valid())).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.create(any(), any())).thenThrow(new RuntimeException("private moderation action"));
        mvc.perform(request(valid()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private moderation action"))));
    }
}
