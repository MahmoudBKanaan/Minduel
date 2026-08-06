package com.minduel.privacy.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.privacy.application.ActorContext;
import com.minduel.privacy.application.ActorContextResolver;
import com.minduel.privacy.application.AuthenticationFailureException;
import com.minduel.privacy.application.GetDeletionStatusUseCase;
import com.minduel.privacy.application.GetExportStatusUseCase;
import com.minduel.privacy.application.ObjectForbiddenException;
import com.minduel.privacy.application.RequestDeletionUseCase;
import com.minduel.privacy.application.RequestExportResult;
import com.minduel.privacy.application.RequestExportUseCase;
import com.minduel.privacy.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class PrivacyRequestExportApiTest {
    private RequestExportUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(RequestExportUseCase.class);
        ActorContextResolver actors = mock(ActorContextResolver.class);
        when(actors.resolve(any()))
                .thenReturn(new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test"));
        mvc = MockMvcBuilders.standaloneSetup(new PrivacyController(
                        mock(GetExportStatusUseCase.class),
                        useCase,
                        mock(RequestDeletionUseCase.class),
                        mock(GetDeletionStatusUseCase.class),
                        actors))
                .setControllerAdvice(new PrivacyApiExceptionHandler())
                .build();
    }

    private MockHttpServletRequestBuilder request(String body) {
        return post("/v1/privacy/export")
                .header("Idempotency-Key", "request-export-key-01")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private String valid() {
        return "{\"format\":\"JSON_ZIP\",\"recentAuthenticationToken\":\"recent-proof\"}";
    }

    @Test
    void success() throws Exception {
        when(useCase.request(any(), any()))
                .thenReturn(new RequestExportResult(
                        UUID.randomUUID(), RequestExportResult.Status.REQUESTED, OffsetDateTime.now()));
        mvc.perform(request(valid()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("REQUESTED"));
    }

    @Test
    void validationFailure() throws Exception {
        mvc.perform(request("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticated() throws Exception {
        when(useCase.request(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(request(valid())).andExpect(status().isUnauthorized());
    }

    @Test
    void objectForbidden() throws Exception {
        when(useCase.request(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(request(valid())).andExpect(status().isForbidden());
    }

    @Test
    void stateConflict() throws Exception {
        when(useCase.request(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(request(valid())).andExpect(status().isConflict());
    }

    @Test
    void safeProblem() throws Exception {
        when(useCase.request(any(), any())).thenThrow(new RuntimeException("private auth proof"));
        mvc.perform(request(valid()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private auth proof"))));
    }
}
