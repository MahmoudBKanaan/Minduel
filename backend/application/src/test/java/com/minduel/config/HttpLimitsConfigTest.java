package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class HttpLimitsConfigTest {

    @Test
    void jpegExceptionIsBoundedAndLimitedToTheAvatarUploadEndpoint() throws Exception {
        assertEquals(204, guarded("/v1/profile/avatars", "image/jpeg", 70_000));
        assertEquals(413, guarded("/v1/profile/avatars", "image/jpeg", 1_048_577));
        assertEquals(415, guarded("/v1/profile/avatars", "application/json", 100));
        assertEquals(415, guarded("/v1/profile", "image/jpeg", 100));
        assertEquals(413, guarded("/v1/profile", "application/json", 70_000));
    }

    private int guarded(String path, String type, int bytes) throws Exception {
        var request = new org.springframework.mock.web.MockHttpServletRequest("POST", path);
        request.setContentType(type);
        request.setContent(new byte[bytes]);
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        new HttpLimitsConfig().minduelContentTypeAndBodyGuard().getFilter()
                .doFilter(request, response, (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res).setStatus(204));
        return response.getStatus();
    }

    @Test
    void ordinaryRestBodyLimitIs64KiB() {
        assertEquals(64 * 1024, HttpLimitsConfig.MAX_ORDINARY_REST_BODY_BYTES);
        assertEquals(8 * 1024, HttpLimitsConfig.MAX_HTTP_HEADER_SIZE_BYTES);
        assertEquals(50, HttpLimitsConfig.MAX_HEADER_COUNT);
        assertEquals(10_000, HttpLimitsConfig.CONNECTION_TIMEOUT_MILLIS);
        assertEquals(20_000, HttpLimitsConfig.KEEP_ALIVE_TIMEOUT_MILLIS);
        assertEquals(30_000, HttpLimitsConfig.REQUEST_TIMEOUT_MILLIS);
        assertEquals("UTF-8", HttpLimitsConfig.defaultCharsetName());
    }

    @Test
    void allowedContentTypesAreJsonUtf8Only() {
        assertTrue(HttpLimitsConfig.isAllowedContentType(MediaType.APPLICATION_JSON_VALUE));
        assertTrue(HttpLimitsConfig.isAllowedContentType("application/json; charset=UTF-8"));
        assertTrue(HttpLimitsConfig.isAllowedContentType("application/json;charset=utf-8"));
        assertFalse(HttpLimitsConfig.isAllowedContentType("text/plain"));
        assertFalse(HttpLimitsConfig.isAllowedContentType("application/xml"));
        assertFalse(HttpLimitsConfig.isAllowedContentType("multipart/form-data"));
    }

    @Test
    void bodyGuardAppliesToOrdinaryPostPutPatchOnly() {
        HttpServletRequest post = mock(HttpServletRequest.class);
        when(post.getMethod()).thenReturn("POST");
        when(post.getRequestURI()).thenReturn("/api/v1/queue");
        assertTrue(HttpLimitsConfig.isOrdinaryRestWithBody(post));

        HttpServletRequest get = mock(HttpServletRequest.class);
        when(get.getMethod()).thenReturn("GET");
        when(get.getRequestURI()).thenReturn("/api/v1/status");
        assertFalse(HttpLimitsConfig.isOrdinaryRestWithBody(get));

        HttpServletRequest actuator = mock(HttpServletRequest.class);
        when(actuator.getMethod()).thenReturn("POST");
        when(actuator.getRequestURI()).thenReturn("/actuator/health");
        assertFalse(HttpLimitsConfig.isOrdinaryRestWithBody(actuator));
    }
}
