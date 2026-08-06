package com.minduel.notification.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.notification.application.ActorContext;
import com.minduel.notification.application.ActorContextResolver;
import com.minduel.notification.application.AuthenticationFailureException;
import com.minduel.notification.application.DeletePushTokenUseCase;
import com.minduel.notification.application.ObjectForbiddenException;
import com.minduel.notification.application.RegisterPushTokenResult;
import com.minduel.notification.application.RegisterPushTokenUseCase;
import com.minduel.notification.application.StateConflictException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class PushTokenRegisterPushTokenApiTest {
    private RegisterPushTokenUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(RegisterPushTokenUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(
                        new PushTokenController(useCase, mock(DeletePushTokenUseCase.class), actors))
                .setControllerAdvice(new NotificationApiExceptionHandler())
                .build();
    }

    private MockHttpServletRequestBuilder request(String body) {
        return post("/v1/devices/push-token")
                .header("Idempotency-Key", "register-push-key-01")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private String valid() {
        return "{\"deviceId\":\"" + UUID.randomUUID()
                + "\",\"provider\":\"FCM\",\"token\":\"opaque-token\",\"appVersion\":\"1.0.0\"}";
    }

    @Test
    void success() throws Exception {
        UUID tokenId = UUID.randomUUID();
        when(useCase.register(any(), any())).thenReturn(new RegisterPushTokenResult(true, tokenId));
        mvc.perform(request(valid()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registered").value(true))
                .andExpect(jsonPath("$.tokenId").value(tokenId.toString()));
    }

    @Test
    void validationFailure() throws Exception {
        mvc.perform(request("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.register(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request(valid())).andExpect(status().isUnauthorized());
    }

    @Test
    void objectForbidden() throws Exception {
        when(useCase.register(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request(valid())).andExpect(status().isForbidden());
    }

    @Test
    void stateConflict() throws Exception {
        when(useCase.register(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request(valid())).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.register(any(), any())).thenThrow(new RuntimeException("private push token"));
        mvc.perform(request(valid()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private push token"))));
    }
}
