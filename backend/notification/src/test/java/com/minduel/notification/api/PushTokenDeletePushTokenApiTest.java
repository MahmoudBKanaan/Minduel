package com.minduel.notification.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.notification.application.ActorContext;
import com.minduel.notification.application.ActorContextResolver;
import com.minduel.notification.application.AuthenticationFailureException;
import com.minduel.notification.application.DeletePushTokenResult;
import com.minduel.notification.application.DeletePushTokenUseCase;
import com.minduel.notification.application.ObjectForbiddenException;
import com.minduel.notification.application.RegisterPushTokenUseCase;
import com.minduel.notification.application.StateConflictException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class PushTokenDeletePushTokenApiTest {
    private DeletePushTokenUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(DeletePushTokenUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(
                        new PushTokenController(mock(RegisterPushTokenUseCase.class), useCase, actors))
                .setControllerAdvice(new NotificationApiExceptionHandler())
                .build();
    }

    @Test
    void success() throws Exception {
        when(useCase.delete(any(), any())).thenReturn(new DeletePushTokenResult(true));
        mvc.perform(delete("/v1/devices/push-token/{tokenId}", UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true));
    }

    @Test
    void validationFailure() throws Exception {
        mvc.perform(delete("/v1/devices/push-token/not-a-uuid")).andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.delete(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(delete("/v1/devices/push-token/{tokenId}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void objectForbidden() throws Exception {
        when(useCase.delete(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(delete("/v1/devices/push-token/{tokenId}", UUID.randomUUID()))
                .andExpect(status().isForbidden());
    }

    @Test
    void stateConflict() throws Exception {
        when(useCase.delete(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(delete("/v1/devices/push-token/{tokenId}", UUID.randomUUID()))
                .andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.delete(any(), any())).thenThrow(new RuntimeException("private token metadata"));
        mvc.perform(delete("/v1/devices/push-token/{tokenId}", UUID.randomUUID()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private token metadata"))));
    }
}
