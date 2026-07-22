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

final class AuthenticationMagicLinkRequestApiTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c10");
    private static final String VALID_BODY =
            "{\"email\":\"person@example.invalid\",\"language\":\"en\",\"redirectNonce\":\"nonce\"}";
    private RequestMagicLinkUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(RequestMagicLinkUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any())).thenReturn(new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new AuthenticationController(
                        mock(AuthenticateProviderUseCase.class),
                        useCase,
                        mock(RedeemMagicLinkUseCase.class),
                        mock(RefreshSessionUseCase.class),
                        mock(LogoutUseCase.class),
                        contexts))
                .setControllerAdvice(new AuthenticationApiExceptionHandler())
                .build();
    }

    @Test
    void returnsNonEnumeratingAcceptedResponse() throws Exception {
        when(useCase.request(any(), any())).thenReturn(new MagicLinkRequestResult(true, 60));
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isAccepted())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.cooldownSeconds").value(60));
    }

    @Test
    void rejectsInvalidTransportInput() throws Exception {
        mvc.perform(request(VALID_BODY.replace("person@example.invalid", "x")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.request(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.request(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OBJECT_FORBIDDEN"));
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.request(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.request(any(), any())).thenThrow(new RuntimeException("private email and secret token"));
        mvc.perform(request(VALID_BODY))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(content().string(not(containsString("private email"))))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }

    private static MockHttpServletRequestBuilder request(String body) {
        return post("/v1/auth/magic-link")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "magic-link-key-00001")
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content(body);
    }
}
