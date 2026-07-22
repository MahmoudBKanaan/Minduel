package com.minduel.battle.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.ActorContextResolver;
import com.minduel.battle.application.AuthenticationFailureException;
import com.minduel.battle.application.GetHistoryUseCase;
import com.minduel.battle.application.HistoryResult;
import com.minduel.battle.application.ObjectForbiddenException;
import com.minduel.battle.application.StateConflictException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class HistoryGetHistoryApiTest {
    private GetHistoryUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(GetHistoryUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new HistoryController(useCase, actors))
                .setControllerAdvice(new BattleApiExceptionHandler())
                .build();
    }

    @Test
    void returnsMinimizedOwnedHistory() throws Exception {
        HistoryResult.HistoryBattle item = new HistoryResult.HistoryBattle(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Conversation",
                OffsetDateTime.now(),
                HistoryResult.Outcome.WIN,
                BigDecimal.TEN,
                BigDecimal.valueOf(9),
                "SafeAlias");
        when(useCase.get(any(), any())).thenReturn(new HistoryResult(List.of(item), null));
        mvc.perform(get("/v1/history").queryParam("language", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].rawOwnScore").value(10))
                .andExpect(jsonPath("$.items[0].opponentAlias").value("SafeAlias"));
    }

    @Test
    void rejectsInvalidLimit() throws Exception {
        mvc.perform(get("/v1/history").queryParam("language", "en").queryParam("limit", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnauthenticatedActor() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(get("/v1/history").queryParam("language", "en")).andExpect(status().isUnauthorized());
    }

    @Test
    void hidesForbiddenHistory() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(get("/v1/history").queryParam("language", "en")).andExpect(status().isForbidden());
    }

    @Test
    void reportsStateConflict() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(get("/v1/history").queryParam("language", "en")).andExpect(status().isConflict());
    }

    @Test
    void emitsSafeProblemResponse() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new RuntimeException("private history"));
        mvc.perform(get("/v1/history").queryParam("language", "en"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private history"))));
    }
}
