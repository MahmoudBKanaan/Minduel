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
import com.minduel.identity.application.LogoutUseCase;
import com.minduel.identity.application.MagicLinkRedeemResult;
import com.minduel.identity.application.ObjectForbiddenException;
import com.minduel.identity.application.RedeemMagicLinkUseCase;
import com.minduel.identity.application.RefreshSessionUseCase;
import com.minduel.identity.application.RequestMagicLinkUseCase;
import com.minduel.identity.application.StateConflictException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class AuthenticationMagicLinkRedeemApiTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c10");
    private static final String VALID_BODY = """
            {"token":"opaque-single-use-token",
             "deviceId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81c11","deviceName":"Pixel"}
            """;
    private RedeemMagicLinkUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(RedeemMagicLinkUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any())).thenReturn(new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new AuthenticationController(
                        mock(AuthenticateProviderUseCase.class),
                        mock(RequestMagicLinkUseCase.class),
                        useCase,
                        mock(RefreshSessionUseCase.class),
                        mock(LogoutUseCase.class),
                        contexts))
                .setControllerAdvice(new AuthenticationApiExceptionHandler())
                .build();
    }

    @Test
    void returnsSessionContractOnSuccess() throws Exception {
        when(useCase.redeem(any(), any()))
                .thenReturn(new MagicLinkRedeemResult(
                        UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c12"),
                        "access",
                        Instant.parse("2026-07-18T12:34:56Z"),
                        "refresh",
                        UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c13"),
                        MagicLinkRedeemResult.OnboardingState.COMPLETE));
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.onboardingState").value("COMPLETE"))
                .andExpect(jsonPath("$.accessToken").value("access"));
    }

    @Test
    void rejectsInvalidTransportInput() throws Exception {
        mvc.perform(request(VALID_BODY.replace("opaque-single-use-token", "")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.redeem(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.redeem(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OBJECT_FORBIDDEN"));
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.redeem(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.redeem(any(), any())).thenThrow(new RuntimeException("raw token must not leak"));
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(content().string(not(containsString("raw token"))))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }

    private static MockHttpServletRequestBuilder request(String body) {
        return post("/v1/auth/magic-link/redeem")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "magic-redeem-key-001")
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content(body);
    }
}
