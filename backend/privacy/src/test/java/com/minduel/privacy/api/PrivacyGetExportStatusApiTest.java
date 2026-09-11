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
import com.minduel.privacy.application.ExportStatusResult;
import com.minduel.privacy.application.GetDeletionStatusUseCase;
import com.minduel.privacy.application.GetExportStatusUseCase;
import com.minduel.privacy.application.ObjectForbiddenException;
import com.minduel.privacy.application.RequestDeletionUseCase;
import com.minduel.privacy.application.RequestExportUseCase;
import com.minduel.privacy.application.StateConflictException;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class PrivacyGetExportStatusApiTest {
    private GetExportStatusUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(GetExportStatusUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new PrivacyController(
                        useCase,
                        mock(RequestExportUseCase.class),
                        mock(RequestDeletionUseCase.class),
                        mock(GetDeletionStatusUseCase.class),
                        actors))
                .setControllerAdvice(new PrivacyApiExceptionHandler())
                .build();
    }

    @Test
    void success() throws Exception {
        UUID id = UUID.randomUUID();
        when(useCase.get(any(), any()))
                .thenReturn(new ExportStatusResult(
                        id,
                        ExportStatusResult.Status.READY,
                        OffsetDateTime.now(),
                        OffsetDateTime.now().plusMinutes(10),
                        URI.create("https://download.invalid/export")));
        mvc.perform(get("/v1/privacy/export").queryParam("requestId", id.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));
    }

    @Test
    void validationFailure() throws Exception {
        mvc.perform(get("/v1/privacy/export").queryParam("requestId", "not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(get("/v1/privacy/export")).andExpect(status().isUnauthorized());
    }

    @Test
    void objectForbidden() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(get("/v1/privacy/export")).andExpect(status().isForbidden());
    }

    @Test
    void stateConflict() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(get("/v1/privacy/export")).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.get(any(), any())).thenThrow(new RuntimeException("private export URL"));
        mvc.perform(get("/v1/privacy/export"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private export URL"))));
    }
}
