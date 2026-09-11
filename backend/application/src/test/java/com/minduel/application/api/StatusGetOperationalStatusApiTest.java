package com.minduel.application.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.application.application.ActorContext;
import com.minduel.application.application.ActorContextResolver;
import com.minduel.application.application.AuthenticationFailureException;
import com.minduel.application.application.GetOperationalStatusUseCase;
import com.minduel.application.application.ObjectForbiddenException;
import com.minduel.application.application.OperationalStatusResult;
import com.minduel.application.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class StatusGetOperationalStatusApiTest {
    private GetOperationalStatusUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(GetOperationalStatusUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any())).thenReturn(new ActorContext(UUID.randomUUID(), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new StatusController(useCase, actors))
                .setControllerAdvice(new StatusApiExceptionHandler())
                .build();
    }

    @Test
    void success() throws Exception {
        when(useCase.get(any(), any()))
                .thenReturn(
                        new OperationalStatusResult(false, List.of(), "1", OffsetDateTime.now(), "status.available"));
        mvc.perform(get("/v1/status").queryParam("clientProtocolVersion", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maintenanceMode").value(false));
    }

    @Test
    void validationFailure() throws Exception {
        mvc.perform(get("/v1/status")).andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedGatewayRejection() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(get("/v1/status").queryParam("clientProtocolVersion", "1")).andExpect(status().isUnauthorized());
    }

    @Test
    void policyForbidden() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(get("/v1/status").queryParam("clientProtocolVersion", "1")).andExpect(status().isForbidden());
    }

    @Test
    void stateConflict() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(get("/v1/status").queryParam("clientProtocolVersion", "1")).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new RuntimeException("private incident"));
        mvc.perform(get("/v1/status").queryParam("clientProtocolVersion", "1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private incident"))));
    }
}
