package com.minduel.identity.api;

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

import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.ActorContextResolver;
import com.minduel.identity.application.AuthenticateProviderUseCase;
import com.minduel.identity.application.AuthenticationFailureException;
import com.minduel.identity.application.LogoutResult;
import com.minduel.identity.application.LogoutUseCase;
import com.minduel.identity.application.ObjectForbiddenException;
import com.minduel.identity.application.RedeemMagicLinkUseCase;
import com.minduel.identity.application.RefreshSessionUseCase;
import com.minduel.identity.application.RequestMagicLinkUseCase;
import com.minduel.identity.application.StateConflictException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class AuthenticationLogoutApiTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c10");
    private LogoutUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(LogoutUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c12")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new AuthenticationController(
                        mock(AuthenticateProviderUseCase.class),
                        mock(RequestMagicLinkUseCase.class),
                        mock(RedeemMagicLinkUseCase.class),
                        mock(RefreshSessionUseCase.class),
                        useCase,
                        contexts))
                .setControllerAdvice(new AuthenticationApiExceptionHandler())
                .build();
    }

    @Test
    void logsOutOwnedSessionIdempotently() throws Exception {
        when(useCase.logout(any(), any())).thenReturn(new LogoutResult(true));
        mvc.perform(request("{\"sessionId\":\"018f6f5e-7b2c-7a41-8f6a-9d49f2d81c13\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.loggedOut").value(true));
    }

    @Test
    void rejectsMissingSessionId() throws Exception {
        mvc.perform(request("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.logout(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request(validBody())).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.logout(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request(validBody())).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.logout(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request(validBody())).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.logout(any(), any())).thenThrow(new RuntimeException("private session token"));
        mvc.perform(request(validBody()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private session"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static String validBody() {
        return "{\"sessionId\":\"018f6f5e-7b2c-7a41-8f6a-9d49f2d81c13\"}";
    }

    private static MockHttpServletRequestBuilder request(String body) {
        return post("/v1/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "logout-session-key-1")
                .content(body);
    }
}
