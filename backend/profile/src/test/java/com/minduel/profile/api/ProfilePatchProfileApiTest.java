package com.minduel.profile.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.minduel.profile.application.PatchProfileResult;
import com.minduel.profile.application.StateConflictException;
import com.minduel.profile.application.UpdateProfileUseCase;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class ProfilePatchProfileApiTest {
    private static final UUID AVATAR_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c81");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c82");
    private UpdateProfileUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(UpdateProfileUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c83")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(
                        new ProfileController(mock(GetOwnProfileUseCase.class), useCase, contexts))
                .setControllerAdvice(new ProfileApiExceptionHandler())
                .build();
    }

    @Test
    void updatesExplicitOwnedProfileFields() throws Exception {
        when(useCase.update(any(), any())).thenReturn(new PatchProfileResult(profile(), 7));
        mvc.perform(validRequest())
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.alias").value("MindfulFalcon"))
                .andExpect(jsonPath("$.version").value(7));
    }

    @Test
    void rejectsInvalidRequest() throws Exception {
        mvc.perform(validRequest().content("{\"alias\":\"!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.update(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(validRequest()).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.update(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(validRequest()).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.update(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(validRequest()).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.update(any(), any())).thenThrow(new RuntimeException("private matching preference"));
        mvc.perform(validRequest())
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private matching preference"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static MockHttpServletRequestBuilder validRequest() {
        return patch("/v1/profile")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "patch-profile-key-01")
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content("""
                        {"alias":"MindfulFalcon","visibility":{"countryBand":false},
                         "matchingUse":{"affinityVector":true}}
                        """);
    }

    private static GetProfileResult profile() {
        return new GetProfileResult(
                "MindfulFalcon",
                AVATAR_ID,
                new GetProfileResult.OptionalFields(null, null, List.of(), null),
                new GetProfileResult.VisibilitySettings(false, false, false, false),
                new GetProfileResult.MatchingSettings(true, false),
                GetProfileResult.Language.en,
                List.of());
    }
}
