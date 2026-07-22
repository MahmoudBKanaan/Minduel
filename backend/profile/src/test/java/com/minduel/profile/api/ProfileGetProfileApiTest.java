package com.minduel.profile.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.profile.application.ActorContext;
import com.minduel.profile.application.ActorContextResolver;
import com.minduel.profile.application.AuthenticationFailureException;
import com.minduel.profile.application.GetOwnProfileUseCase;
import com.minduel.profile.application.GetProfileResult;
import com.minduel.profile.application.ObjectForbiddenException;
import com.minduel.profile.application.StateConflictException;
import com.minduel.profile.application.UpdateProfileUseCase;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class ProfileGetProfileApiTest {
    private static final UUID AVATAR_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c71");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c72");
    private GetOwnProfileUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(GetOwnProfileUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c73")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(
                        new ProfileController(useCase, mock(UpdateProfileUseCase.class), contexts))
                .setControllerAdvice(new ProfileApiExceptionHandler())
                .build();
    }

    @Test
    void returnsOwnedProfileWithSeparatedPrivacyControls() throws Exception {
        when(useCase.get(any(), any()))
                .thenReturn(new GetProfileResult(
                        "MindfulFalcon",
                        AVATAR_ID,
                        new GetProfileResult.OptionalFields("GCC", null, List.of("books"), null),
                        new GetProfileResult.VisibilitySettings(false, false, true, false),
                        new GetProfileResult.MatchingSettings(true, false),
                        GetProfileResult.Language.en,
                        List.of(GetProfileResult.ContentBoundary.GAMBLING)));
        mvc.perform(profileRequest())
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.alias").value("MindfulFalcon"))
                .andExpect(jsonPath("$.visibilitySettings.countryBand").value(false))
                .andExpect(jsonPath("$.matchingSettings.affinityVector").value(true));
    }

    @Test
    void mapsValidationFailure() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new IllegalArgumentException("invalid query"));
        mvc.perform(profileRequest()).andExpect(status().isBadRequest());
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(profileRequest()).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(profileRequest()).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(profileRequest()).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new RuntimeException("private profile attribute"));
        mvc.perform(profileRequest())
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private profile attribute"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder profileRequest() {
        return get("/v1/profile").header("X-Correlation-Id", CORRELATION_ID.toString());
    }
}
