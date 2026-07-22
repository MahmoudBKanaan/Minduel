package com.minduel.profile.api;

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

import com.minduel.profile.application.ActorContext;
import com.minduel.profile.application.ActorContextResolver;
import com.minduel.profile.application.AuthenticationFailureException;
import com.minduel.profile.application.CreateBlockResult;
import com.minduel.profile.application.CreateBlockUseCase;
import com.minduel.profile.application.ObjectForbiddenException;
import com.minduel.profile.application.RemoveBlockUseCase;
import com.minduel.profile.application.StateConflictException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class BlockCreateBlockApiTest {
    private static final UUID BLOCK_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81ca0");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81ca1");
    private CreateBlockUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(CreateBlockUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81ca2")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new BlockController(useCase, mock(RemoveBlockUseCase.class), contexts))
                .setControllerAdvice(new ProfileApiExceptionHandler())
                .build();
    }

    @Test
    void createsImmediateActiveBlock() throws Exception {
        when(useCase.create(any(), any()))
                .thenReturn(new CreateBlockResult(BLOCK_ID, OffsetDateTime.parse("2026-07-18T10:00:00Z"), true));
        mvc.perform(validRequest())
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.blockId").value(BLOCK_ID.toString()))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void rejectsInvalidRequest() throws Exception {
        mvc.perform(validRequest().content("{\"targetParticipantId\":\"invalid\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.create(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(validRequest()).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.create(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(validRequest()).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.create(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(validRequest()).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.create(any(), any())).thenThrow(new RuntimeException("private report context"));
        mvc.perform(validRequest())
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private report context"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static MockHttpServletRequestBuilder validRequest() {
        return post("/v1/blocks")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "create-block-key-01")
                .header("X-Correlation-Id", CORRELATION_ID.toString())
                .content("""
                        {"targetParticipantId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81ca3",
                         "contextType":"BATTLE","contextId":"018f6f5e-7b2c-7a41-8f6a-9d49f2d81ca4"}
                        """);
    }
}
