package com.minduel.profile.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minduel.profile.application.ActorContext;
import com.minduel.profile.application.ActorContextResolver;
import com.minduel.profile.application.AuthenticationFailureException;
import com.minduel.profile.application.CreateBlockUseCase;
import com.minduel.profile.application.DeleteBlockResult;
import com.minduel.profile.application.ObjectForbiddenException;
import com.minduel.profile.application.RemoveBlockUseCase;
import com.minduel.profile.application.StateConflictException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

final class BlockDeleteBlockApiTest {
    private static final UUID BLOCK_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cb1");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cb2");
    private RemoveBlockUseCase useCase;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        useCase = mock(RemoveBlockUseCase.class);
        ActorContextResolver contexts = mock(ActorContextResolver.class);
        when(contexts.resolve(any()))
                .thenReturn(new ActorContext(
                        CORRELATION_ID,
                        Optional.of(UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cb3")),
                        "127.0.0.1"));
        mvc = MockMvcBuilders.standaloneSetup(new BlockController(mock(CreateBlockUseCase.class), useCase, contexts))
                .setControllerAdvice(new ProfileApiExceptionHandler())
                .build();
    }

    @Test
    void removesOwnedBlock() throws Exception {
        when(useCase.remove(any(), any())).thenReturn(new DeleteBlockResult(true));
        mvc.perform(deleteBlock(BLOCK_ID.toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", CORRELATION_ID.toString()))
                .andExpect(jsonPath("$.removed").value(true));
    }

    @Test
    void rejectsInvalidBlockIdentifier() throws Exception {
        mvc.perform(deleteBlock("not-a-uuid")).andExpect(status().isBadRequest());
    }

    @Test
    void mapsUnauthenticated() throws Exception {
        when(useCase.remove(any(), any())).thenThrow(new AuthenticationFailureException());
        mvc.perform(deleteBlock(BLOCK_ID.toString())).andExpect(status().isUnauthorized());
    }

    @Test
    void mapsObjectForbidden() throws Exception {
        when(useCase.remove(any(), any())).thenThrow(new ObjectForbiddenException());
        mvc.perform(deleteBlock(BLOCK_ID.toString())).andExpect(status().isForbidden());
    }

    @Test
    void mapsStateConflict() throws Exception {
        when(useCase.remove(any(), any())).thenThrow(new StateConflictException());
        mvc.perform(deleteBlock(BLOCK_ID.toString())).andExpect(status().isConflict());
    }

    @Test
    void unexpectedFailureReturnsSafeProblem() throws Exception {
        when(useCase.remove(any(), any())).thenThrow(new RuntimeException("private block edge"));
        mvc.perform(deleteBlock(BLOCK_ID.toString()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("private block edge"))))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    private static MockHttpServletRequestBuilder deleteBlock(String blockId) {
        return delete("/v1/blocks/{blockId}", blockId)
                .header("Idempotency-Key", "delete-block-key-01")
                .header("X-Correlation-Id", CORRELATION_ID.toString());
    }
}
