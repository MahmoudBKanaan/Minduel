package com.minduel.catalogue.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.catalogue.application.ActorContext;
import com.minduel.catalogue.application.ActorContextResolver;
import com.minduel.catalogue.application.AuthenticationFailureException;
import com.minduel.catalogue.application.GetCompetitionResult;
import com.minduel.catalogue.application.GetCompetitionUseCase;
import com.minduel.catalogue.application.ObjectForbiddenException;
import com.minduel.catalogue.application.SearchCompetitionsUseCase;
import com.minduel.catalogue.application.StateConflictException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class CompetitionGetCompetitionApiTest {
    private static final UUID ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81d00");
    private GetCompetitionUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        useCase = mock(GetCompetitionUseCase.class);
        ActorContextResolver a = mock(ActorContextResolver.class);
        when(a.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(
                        new CompetitionController(mock(SearchCompetitionsUseCase.class), useCase, a))
                .setControllerAdvice(new CatalogueApiExceptionHandler())
                .build();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req(String id) {
        return get("/v1/competitions/{id}", id).queryParam("language", "en");
    }

    @Test
    void success() throws Exception {
        when(useCase.get(any(), any()))
                .thenReturn(new GetCompetitionResult(
                        ID,
                        UUID.randomUUID(),
                        1,
                        "Title",
                        "Description",
                        List.of("Example"),
                        GetCompetitionResult.Difficulty.BEGINNER,
                        600,
                        List.of(),
                        GetCompetitionResult.ActivityBucket.ACTIVE,
                        true));
        mvc.perform(req(ID.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.joinable").value(true));
    }

    @Test
    void validation() throws Exception {
        mvc.perform(req("invalid")).andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(req(ID.toString())).andExpect(status().isUnauthorized());
    }

    @Test
    void forbidden() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(req(ID.toString())).andExpect(status().isForbidden());
    }

    @Test
    void conflict() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(req(ID.toString())).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new RuntimeException("private vectors"));
        mvc.perform(req(ID.toString()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private vectors"))));
    }
}
