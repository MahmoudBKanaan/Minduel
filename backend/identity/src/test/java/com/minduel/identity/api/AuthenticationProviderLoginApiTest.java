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
import com.minduel.identity.application.ObjectForbiddenException;
import com.minduel.identity.application.ProviderLoginResult;
import com.minduel.identity.application.RedeemMagicLinkUseCase;
import com.minduel.identity.application.RefreshSessionUseCase;
import com.minduel.identity.application.RequestMagicLinkUseCase;
import com.minduel.identity.application.StateConflictException;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class AuthenticationProviderLoginApiTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c10");
    private static final String VALID_BODY = """
            {"provider":"GOOGLE","assertion":"signed-provider-assertion","nonce":"nonce",
             "deviceId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81c11","deviceName":"Pixel",
             "language":"en"}
            """;
    private AuthenticateProviderUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(AuthenticateProviderUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any())).thenReturn(new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1"));
        RequestMagicLinkUseCase magicLinks = mock(RequestMagicLinkUseCase.class);
        mvc = MockMvcBuilders.standaloneSetup(new AuthenticationController(
                        useCase,
                        magicLinks,
                        mock(RedeemMagicLinkUseCase.class),
                        mock(RefreshSessionUseCase.class),
                        mock(LogoutUseCase.class),
                        contexts))
                .setControllerAdvice(new AuthenticationApiExceptionHandler())
                .build();
    }

    @Test
    void returnsGeneratedContractOnSuccess() throws Exception {
        when(useCase.authenticate(any(), any()))
                .thenReturn(new ProviderLoginResult(
                        UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c12"),
                        "access",
                        Instant.parse("2026-07-18T12:34:56Z"),
                        "refresh",
                        UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c13"),
                        ProviderLoginResult.OnboardingState.REQUIRES_POLICIES,
                        Map.of("terms", "2.0")));
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.onboardingState").value("REQUIRES_POLICIES"))
                .andExpect(jsonPath("$.requiredPolicyVersions.terms").value("2.0"));
    }

    @Test
    void rejectsInvalidTransportInput() throws Exception {
        mvc.perform(request(VALID_BODY.replace("signed-provider-assertion", "")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void mapsUnauthenticatedProviderAssertion() throws Exception {
        when(useCase.authenticate(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.authenticate(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OBJECT_FORBIDDEN"));
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.authenticate(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void unexpectedFailureReturnsSafeProblemWithoutExceptionDetail() throws Exception {
        when(useCase.authenticate(any(), any())).thenThrow(new RuntimeException("secret token=do-not-expose"));
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(content().string(not(containsString("do-not-expose"))))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request(String body) {
        return post("/v1/auth/provider")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "provider-login-key-0001")
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content(body);
    }
}
