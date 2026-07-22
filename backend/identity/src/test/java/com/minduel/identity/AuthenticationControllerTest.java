package com.minduel.identity;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.identity.api.AuthenticationApiExceptionHandler;
import com.minduel.identity.api.AuthenticationController;
import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.ActorContextResolver;
import com.minduel.identity.application.AuthenticateProviderUseCase;
import com.minduel.identity.application.AuthenticationFailureException;
import com.minduel.identity.application.LogoutUseCase;
import com.minduel.identity.application.MagicLinkRequestResult;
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

/**
 * Controller-level authentication failures are generic (no account enumeration / secret leakage).
 */
class AuthenticationControllerTest {

    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c10");
    private static final String IDEMPOTENCY = "idempotency-key-70xx";

    private RequestMagicLinkUseCase magicLinkRequest;
    private AuthenticateProviderUseCase providerLogin;
    private RedeemMagicLinkUseCase magicLinkRedeem;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        magicLinkRequest = mock(RequestMagicLinkUseCase.class);
        providerLogin = mock(AuthenticateProviderUseCase.class);
        magicLinkRedeem = mock(RedeemMagicLinkUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any())).thenReturn(new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new AuthenticationController(
                        providerLogin,
                        magicLinkRequest,
                        magicLinkRedeem,
                        mock(RefreshSessionUseCase.class),
                        mock(LogoutUseCase.class),
                        contexts))
                .setControllerAdvice(new AuthenticationApiExceptionHandler())
                .build();
    }

    @Test
    void magicLinkAlwaysReturnsGenericAcceptedShapeForExistingOrUnknownEmails() throws Exception {
        when(magicLinkRequest.request(any(), any())).thenReturn(new MagicLinkRequestResult(true, 60));
        String known = """
                {"email":"known@example.invalid","language":"en","redirectNonce":"nonce-a"}
                """;
        String unknown = """
                {"email":"unknown@example.invalid","language":"en","redirectNonce":"nonce-b"}
                """;
        mvc.perform(magicLink(known))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.cooldownSeconds").value(60))
                .andExpect(content().string(not(containsString("known@example.invalid"))))
                .andExpect(content().string(not(containsString("does not exist"))));
        mvc.perform(magicLink(unknown))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.cooldownSeconds").value(60))
                .andExpect(content().string(not(containsString("unknown@example.invalid"))))
                .andExpect(content().string(not(containsString("not found"))));
    }

    @Test
    void authenticationFailuresAreGenericWithoutAccountHints() throws Exception {
        when(providerLogin.authenticate(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(provider("""
                {"provider":"GOOGLE","assertion":"signed-provider-assertion","nonce":"nonce",
                 "deviceId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81c11","deviceName":"Pixel",
                 "language":"en"}
                """))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"))
                .andExpect(jsonPath("$.detail").value("Authentication failed"))
                .andExpect(content().string(not(containsString("account"))))
                .andExpect(content().string(not(containsString("email"))))
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()));
    }

    @Test
    void redeemFailuresDoNotEnumerateTokenOrAccountState() throws Exception {
        when(magicLinkRedeem.redeem(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(redeem("""
                {"token":"one-time-secret-token-value","deviceId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81c11",
                 "deviceName":"Pixel"}
                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"))
                .andExpect(content().string(not(containsString("one-time-secret-token-value"))))
                .andExpect(content().string(not(containsString("expired"))))
                .andExpect(content().string(not(containsString("already redeemed"))));
    }

    @Test
    void forbiddenAndConflictRemainGenericSafeProblems() throws Exception {
        when(providerLogin.authenticate(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(provider("""
                {"provider":"GOOGLE","assertion":"signed-provider-assertion","nonce":"nonce",
                 "deviceId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81c11","deviceName":"Pixel",
                 "language":"en"}
                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OBJECT_FORBIDDEN"))
                .andExpect(content().string(not(containsString("suspended"))))
                .andExpect(content().string(not(containsString("banned"))));

        reset(providerLogin);
        when(providerLogin.authenticate(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(provider("""
                {"provider":"GOOGLE","assertion":"signed-provider-assertion","nonce":"nonce",
                 "deviceId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81c11","deviceName":"Pixel",
                 "language":"en"}
                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void unexpectedErrorsDoNotLeakSecrets() throws Exception {
        when(magicLinkRequest.request(any(), any()))
                .thenThrow(new RuntimeException("sql dump person@secret.example token=abc"));
        mvc.perform(magicLink("""
                {"email":"person@example.invalid","language":"en","redirectNonce":"nonce"}
                """))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("person@secret.example"))))
                .andExpect(content().string(not(containsString("token=abc"))));
    }

    private static MockHttpServletRequestBuilder magicLink(String body) {
        return post("/v1/auth/magic-link")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", IDEMPOTENCY)
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content(body);
    }

    private static MockHttpServletRequestBuilder provider(String body) {
        return post("/v1/auth/provider")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", IDEMPOTENCY)
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content(body);
    }

    private static MockHttpServletRequestBuilder redeem(String body) {
        return post("/v1/auth/magic-link/redeem")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", IDEMPOTENCY)
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content(body);
    }
}
