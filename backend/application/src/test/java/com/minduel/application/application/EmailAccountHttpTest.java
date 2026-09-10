package com.minduel.application.application;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.minduel.application.api.EmailAccountController;
import com.minduel.identity.application.ActorContextResolver;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

class EmailAccountHttpTest {
    private static final String REGISTER = """
            {"email":"test@example.test","password":"synthetic-password","name":"Test Person",
             "sex":"OTHER","ageBand":"AGE_18_29","deviceId":"aaaaaaaa-aaaa-4aaa-aaaa-aaaaaaaaaaaa",
             "deviceName":"Test","challengeId":"bbbbbbbb-bbbb-4bbb-bbbb-bbbbbbbbbbbb","code":"123456"}
            """;

    @Test
    void incorrectCodeReturns401AndNeverExposesTheSubmittedPassword() throws Exception {
        var service = mock(EmailAccountService.class);
        when(service.register(any(), any())).thenThrow(new EmailAccountService.InvalidCredentials());
        var mvc = MockMvcBuilders.standaloneSetup(new EmailAccountController(service, mock(ActorContextResolver.class)))
                .build();
        var response = mvc.perform(post("/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTER))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Unable to complete authentication with the submitted credentials."))
                .andReturn().getResponse();
        assertFalse(response.getContentAsString().contains("synthetic-password"));
    }

    @Test
    void rateLimitRemains429AndInvalidInputRemains400() throws Exception {
        var service = mock(EmailAccountService.class);
        when(service.sendCode(anyString(), anyString(), anyString(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait"));
        var mvc = MockMvcBuilders.standaloneSetup(new EmailAccountController(service, mock(ActorContextResolver.class)))
                .build();
        mvc.perform(post("/v1/auth/email-code").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"test@example.test\",\"purpose\":\"REGISTER\",\"language\":\"en\"}"))
                .andExpect(status().isTooManyRequests());
        mvc.perform(post("/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER.replace("synthetic-password", "short")))
                .andExpect(status().isBadRequest());
    }
    @Test
    void productionJsonOmitsLocalCodeProperty() throws Exception {
        var service = mock(EmailAccountService.class);
        when(service.sendCode(anyString(), anyString(), anyString(), any())).thenReturn(
                new EmailAccountService.CodeSent(java.util.UUID.randomUUID(), 60, 600, null));
        var mvc = MockMvcBuilders.standaloneSetup(new EmailAccountController(service, mock(ActorContextResolver.class))).build();
        var response = mvc.perform(post("/v1/auth/email-code").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"test@example.test\",\"purpose\":\"REGISTER\",\"language\":\"en\"}"))
                .andExpect(status().isAccepted()).andReturn().getResponse();
        assertFalse(response.getContentAsString().contains("localDevelopmentCode"));
    }
}
