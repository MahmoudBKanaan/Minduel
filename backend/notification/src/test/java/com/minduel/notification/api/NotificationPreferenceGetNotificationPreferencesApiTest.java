package com.minduel.notification.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.notification.application.ActorContext;
import com.minduel.notification.application.ActorContextResolver;
import com.minduel.notification.application.AuthenticationFailureException;
import com.minduel.notification.application.GetNotificationPreferencesUseCase;
import com.minduel.notification.application.NotificationPreferencesResult;
import com.minduel.notification.application.ObjectForbiddenException;
import com.minduel.notification.application.StateConflictException;
import com.minduel.notification.application.UpdateNotificationPreferencesUseCase;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class NotificationPreferenceGetNotificationPreferencesApiTest {
    private GetNotificationPreferencesUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(GetNotificationPreferencesUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new NotificationPreferenceController(
                        useCase, mock(UpdateNotificationPreferencesUseCase.class), actors))
                .setControllerAdvice(new NotificationApiExceptionHandler())
                .build();
    }

    @Test
    void success() throws Exception {
        when(useCase.get(any(), any()))
                .thenReturn(new NotificationPreferencesResult(true, true, true, false, false, 3));
        mvc.perform(get("/v1/notifications/preferences"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.accountSecurity").value(true));
    }

    @Test
    void validationFailure() throws Exception {
        mvc.perform(get("/v1/notifications/preferences").header("X-Correlation-Id", "invalid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(get("/v1/notifications/preferences")).andExpect(status().isUnauthorized());
    }

    @Test
    void objectForbidden() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(get("/v1/notifications/preferences")).andExpect(status().isForbidden());
    }

    @Test
    void stateConflict() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(get("/v1/notifications/preferences")).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new RuntimeException("private preferences"));
        mvc.perform(get("/v1/notifications/preferences"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private preferences"))));
    }
}
