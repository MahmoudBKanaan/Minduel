package com.minduel.notification.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.notification.application.ActorContext;
import com.minduel.notification.application.ActorContextResolver;
import com.minduel.notification.application.AuthenticationFailureException;
import com.minduel.notification.application.GetNotificationPreferencesUseCase;
import com.minduel.notification.application.ObjectForbiddenException;
import com.minduel.notification.application.StateConflictException;
import com.minduel.notification.application.UpdateNotificationPreferencesUseCase;
import com.minduel.notification.application.UpdatedNotificationPreferencesResult;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class NotificationPreferencePatchNotificationPreferencesApiTest {
    private UpdateNotificationPreferencesUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(UpdateNotificationPreferencesUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new NotificationPreferenceController(
                        mock(GetNotificationPreferencesUseCase.class), useCase, actors))
                .setControllerAdvice(new NotificationApiExceptionHandler())
                .build();
    }

    private MockHttpServletRequestBuilder request(String body) {
        return patch("/v1/notifications/preferences")
                .header("Idempotency-Key", "patch-notification-01")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private String valid() {
        return "{\"match\":true,\"accountSecurity\":true,\"moderation\":true,\"operations\":false,\"marketing\":false,\"expectedVersion\":2}";
    }

    @Test
    void success() throws Exception {
        when(useCase.update(any(), any()))
                .thenReturn(new UpdatedNotificationPreferencesResult(true, true, true, false, false, 3));
        mvc.perform(request(valid()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3));
    }

    @Test
    void validationFailure() throws Exception {
        mvc.perform(request("{\"expectedVersion\":2}")).andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.update(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request(valid())).andExpect(status().isUnauthorized());
    }

    @Test
    void objectForbidden() throws Exception {
        when(useCase.update(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request(valid())).andExpect(status().isForbidden());
    }

    @Test
    void stateConflict() throws Exception {
        when(useCase.update(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request(valid())).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.update(any(), any())).thenThrow(new RuntimeException("private preference state"));
        mvc.perform(request(valid()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private preference state"))));
    }
}
