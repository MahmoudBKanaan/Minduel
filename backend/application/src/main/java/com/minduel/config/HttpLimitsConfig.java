package com.minduel.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.filter.ForwardedHeaderFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Edge-level HTTP limits for ordinary REST (KB §17.4 / D-030): 64 KiB request body, bounded
 * headers, allow-listed content types, and a safe forwarded-header policy (no trust of client
 * spoofed {@code X-Forwarded-*} unless the platform terminates TLS at a controlled proxy and
 * strips untrusted hops).
 */
@Configuration
public class HttpLimitsConfig {
    /** Ordinary REST JSON/command body limit (64 KiB). */
    public static final int MAX_ORDINARY_REST_BODY_BYTES = 64 * 1024;

    /** Max HTTP header size (request line + headers) for Tomcat. */
    public static final int MAX_HTTP_HEADER_SIZE_BYTES = 8 * 1024;

    /** Max number of request headers. */
    public static final int MAX_HEADER_COUNT = 50;

    public static final int CONNECTION_TIMEOUT_MILLIS = 10_000;
    public static final int KEEP_ALIVE_TIMEOUT_MILLIS = 20_000;
    public static final int REQUEST_TIMEOUT_MILLIS = 30_000;

    /** Allowed Content-Type values for state-changing ordinary REST (charset optional). */
    public static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            MediaType.APPLICATION_JSON_VALUE, "application/json;charset=utf-8", "application/json;charset=UTF-8");

    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> minduelTomcatLimits() {
        return factory -> factory.addConnectorCustomizers(connector -> {
            connector.setMaxPostSize(MAX_ORDINARY_REST_BODY_BYTES);
            connector.setMaxSavePostSize(MAX_ORDINARY_REST_BODY_BYTES);
            connector.setProperty("maxHttpHeaderSize", Integer.toString(MAX_HTTP_HEADER_SIZE_BYTES));
            connector.setProperty("maxHeaderCount", Integer.toString(MAX_HEADER_COUNT));
            connector.setProperty("connectionTimeout", Integer.toString(CONNECTION_TIMEOUT_MILLIS));
            connector.setProperty("keepAliveTimeout", Integer.toString(KEEP_ALIVE_TIMEOUT_MILLIS));
            connector.setProperty("asyncTimeout", Integer.toString(REQUEST_TIMEOUT_MILLIS));
            connector.setProperty("disableUploadTimeout", "false");
        });
    }

    /**
     * Processes {@code Forwarded}/{@code X-Forwarded-*} only after the platform edge. Application
     * instances should run behind a trusted proxy that overwrites these headers; the filter is
     * registered so scheme/host are consistent without enabling open redirect / IP spoofing in
     * business logic (handlers must not treat remote IP as sole auth).
     */
    @Bean
    FilterRegistrationBean<ForwardedHeaderFilter> minduelForwardedHeaderFilter() {
        ForwardedHeaderFilter filter = new ForwardedHeaderFilter();
        // Relative redirects stay relative — safer default.
        filter.setRelativeRedirects(true);
        FilterRegistrationBean<ForwardedHeaderFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.setName("minduelForwardedHeaderFilter");
        return registration;
    }

    @Bean
    FilterRegistrationBean<Filter> minduelContentTypeAndBodyGuard() {
        HttpDdosAdmission admission = new HttpDdosAdmission();
        OncePerRequestFilter guard = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(
                    HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
                    throws ServletException, IOException {
                HttpDdosAdmission.Decision decision = admission.evaluate(request);
                if (!decision.allowed()) {
                    if (decision.status() == 429) {
                        response.setHeader("Retry-After", Integer.toString(HttpDdosAdmission.WINDOW_SECONDS));
                        response.setHeader("Cache-Control", "no-store");
                    } else if (decision.status() == 405) {
                        response.setHeader("Allow", String.join(", ", HttpDdosAdmission.ALLOWED_METHODS));
                    }
                    response.sendError(decision.status(), decision.message());
                    return;
                }
                if (isOrdinaryRestWithBody(request)) {
                    boolean avatarUpload = HttpMethod.POST.matches(request.getMethod())
                            && "/v1/profile/avatars".equals(request.getRequestURI());
                    String contentType = request.getContentType();
                    boolean allowedType = contentType != null && (avatarUpload
                            ? MediaType.IMAGE_JPEG_VALUE.equalsIgnoreCase(contentType.strip())
                            : isAllowedContentType(contentType));
                    if (!allowedType) {
                        response.sendError(HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE, "Unsupported Media Type");
                        return;
                    }
                    int contentLength = request.getContentLength();
                    if (contentLength < 0) {
                        response.sendError(411, "Length Required");
                        return;
                    }
                    int maximumBytes = avatarUpload
                            ? com.minduel.application.application.ProfileAvatarImageService.MAX_BYTES
                            : MAX_ORDINARY_REST_BODY_BYTES;
                    if (contentLength > maximumBytes) {
                        response.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "Payload Too Large");
                        return;
                    }
                }
                if (request.getHeaderNames() != null) {
                    int count = 0;
                    var names = request.getHeaderNames();
                    while (names.hasMoreElements()) {
                        names.nextElement();
                        count++;
                        if (count > MAX_HEADER_COUNT) {
                            response.sendError(431);
                            return;
                        }
                    }
                }
                filterChain.doFilter(request, response);
            }
        };
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(guard);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        registration.setName("minduelContentTypeAndBodyGuard");
        return registration;
    }

    static boolean isOrdinaryRestWithBody(HttpServletRequest request) {
        String method = request.getMethod();
        if (method == null) {
            return false;
        }
        String m = method.toUpperCase(Locale.ROOT);
        if (!(HttpMethod.POST.matches(m) || HttpMethod.PUT.matches(m) || HttpMethod.PATCH.matches(m))) {
            return false;
        }
        String path = request.getRequestURI();
        if (path == null) {
            return true;
        }
        // Actuator and media uploads are not "ordinary REST JSON" — media has separate limits.
        return !path.startsWith("/actuator") && !path.startsWith("/internal/media");
    }

    static boolean isAllowedContentType(String contentType) {
        String normalized = contentType.toLowerCase(Locale.ROOT).replace(" ", "");
        if (normalized.startsWith(MediaType.APPLICATION_JSON_VALUE)) {
            // application/json or application/json;charset=utf-8
            if (normalized.equals(MediaType.APPLICATION_JSON_VALUE)) {
                return true;
            }
            return normalized.startsWith("application/json;") && normalized.contains("charset=utf-8");
        }
        return false;
    }

    /** Documented UTF-8 default for JSON APIs. */
    public static String defaultCharsetName() {
        return StandardCharsets.UTF_8.name();
    }
}
