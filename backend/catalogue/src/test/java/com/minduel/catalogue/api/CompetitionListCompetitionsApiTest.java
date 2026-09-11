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
import com.minduel.catalogue.application.GetCompetitionUseCase;
import com.minduel.catalogue.application.ListCompetitionsResult;
import com.minduel.catalogue.application.ObjectForbiddenException;
import com.minduel.catalogue.application.SearchCompetitionsUseCase;
import com.minduel.catalogue.application.StateConflictException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class CompetitionListCompetitionsApiTest {
    private SearchCompetitionsUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        useCase = mock(SearchCompetitionsUseCase.class);
        ActorContextResolver a = mock(ActorContextResolver.class);
        when(a.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new CompetitionController(useCase, mock(GetCompetitionUseCase.class), a))
                .setControllerAdvice(new CatalogueApiExceptionHandler())
                .build();
    }

    private MockHttpServletRequestBuilder req() {
        return get("/v1/competitions").queryParam("language", "en");
    }

    @Test
    void success() throws Exception {
        when(useCase.search(any(), any()))
                .thenReturn(new ListCompetitionsResult(
                        List.of(new ListCompetitionsResult.Item(
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                "Title",
                                "Summary",
                                "SOCIAL",
                                ListCompetitionsResult.Difficulty.BEGINNER,
                                List.of())),
                        null,
                        ListCompetitionsResult.ActivityBucket.QUIET));
        mvc.perform(req())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].title").value("Title"));
    }

    @Test
    void validation() throws Exception {
        mvc.perform(get("/v1/competitions").queryParam("language", "fr")).andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.search(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(req()).andExpect(status().isUnauthorized());
    }

    @Test
    void forbidden() throws Exception {
        when(useCase.search(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(req()).andExpect(status().isForbidden());
    }

    @Test
    void conflict() throws Exception {
        when(useCase.search(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(req()).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.search(any(), any())).thenThrow(new RuntimeException("private catalogue state"));
        mvc.perform(req())
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private catalogue state"))));
    }
}
