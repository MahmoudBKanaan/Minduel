package com.minduel.privacy.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.privacy.application.ActorContext;
import com.minduel.privacy.application.ActorContextResolver;
import com.minduel.privacy.application.AuthenticationFailureException;
import com.minduel.privacy.application.DeletionStatusResult;
import com.minduel.privacy.application.GetDeletionStatusUseCase;
import com.minduel.privacy.application.GetExportStatusUseCase;
import com.minduel.privacy.application.ObjectForbiddenException;
import com.minduel.privacy.application.RequestDeletionUseCase;
import com.minduel.privacy.application.RequestExportUseCase;
import com.minduel.privacy.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class PrivacyGetDeletionStatusApiTest {
    private GetDeletionStatusUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(GetDeletionStatusUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new PrivacyController(
                        mock(GetExportStatusUseCase.class),
                        mock(RequestExportUseCase.class),
                        mock(RequestDeletionUseCase.class),
                        useCase,
                        actors))
                .setControllerAdvice(new PrivacyApiExceptionHandler())
                .build();
    }

    @Test
    void success() throws Exception {
        when(useCase.get(any(), any()))
                .thenReturn(new DeletionStatusResult(
                        UUID.randomUUID(),
                        DeletionStatusResult.Status.COMPLETED,
                        List.of("financial audit record"),
                        OffsetDateTime.now()));
        mvc.perform(get("/v1/privacy/deletion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void validationFailure() throws Exception {
        mvc.perform(get("/v1/privacy/deletion").header("X-Correlation-Id", "invalid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(get("/v1/privacy/deletion")).andExpect(status().isUnauthorized());
    }

    @Test
    void objectForbidden() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(get("/v1/privacy/deletion")).andExpect(status().isForbidden());
    }

    @Test
    void stateConflict() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(get("/v1/privacy/deletion")).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new RuntimeException("private retained data"));
        mvc.perform(get("/v1/privacy/deletion"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private retained data"))));
    }
}
