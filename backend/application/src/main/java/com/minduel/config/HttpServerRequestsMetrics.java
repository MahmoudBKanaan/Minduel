package com.minduel.config;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for the Micrometer {@code http.server.requests} metric (KB NFR-016,
 * NFR-037 §29).
 *
 * <p>Allowed labels only: {@code method}, {@code uri} (route <em>template</em>, never raw path IDs),
 * and {@code status} (HTTP <em>status class</em> such as {@code 2xx}). Account IDs, vectors, aliases,
 * report notes, tokens and other high-cardinality private values are rejected as label values.
 */
public final class HttpServerRequestsMetrics {
    public static final String METRIC_NAME = "http.server.requests";

    /** HTTP method tag (Spring / Micrometer convention). */
    public static final String LABEL_METHOD = "method";

    /**
     * Route template tag. Named {@code uri} to match the standard {@code http.server.requests}
     * series; the <em>value</em> must be a path pattern ({@code /x/{id}}), never a raw path with
     * path-variable substitution.
     */
    public static final String LABEL_URI = "uri";

    /** Status class tag (values {@code 1xx}…{@code 5xx}, {@code unknown}). */
    public static final String LABEL_STATUS = "status";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_METHOD, LABEL_URI, LABEL_STATUS);

    public static final String UNKNOWN_ROUTE = "UNKNOWN";
    public static final String ROOT_ROUTE = "/";
    public static final String METHOD_OTHER = "OTHER";

    private static final Pattern UUID_SEGMENT =
            Pattern.compile("(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");
    private static final Pattern LONG_NUMERIC_ID = Pattern.compile("^[0-9]{6,}$");
    private static final Pattern LONG_HEX_TOKEN = Pattern.compile("(?i)^[0-9a-f]{16,}$");
    private static final Pattern JWT_LIKE = Pattern.compile("(?i)^[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+$");
    private static final Pattern BEARER_OR_TOKEN =
            Pattern.compile("(?i).*(token|bearer|authorization|session[_-]?key).*");
    private static final Pattern VECTOR_HINT =
            Pattern.compile("(?i).*(affinity[_-]?vector|raw[_-]?vector|\\[\\s*-?\\d).*");
    private static final Pattern REPORT_NOTE_HINT = Pattern.compile("(?i).*(report[_-]?note|moderator[_-]?note).*");
    private static final Pattern ALIAS_QUERY_HINT = Pattern.compile("(?i).*(alias|display[_-]?name)\\s*[=:].+");
    private static final Pattern ACCOUNT_ID_HINT =
            Pattern.compile("(?i).*(account[_-]?id|user[_-]?id|participant[_-]?id)\\s*[=:].+");
    private static final Set<String> KNOWN_METHODS =
            Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS", "TRACE");

    private HttpServerRequestsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    /**
     * Maps an HTTP status code to a status class label value ({@code 2xx}, …). Full status codes are
     * not permitted as label values for this metric.
     */
    public static String statusClass(int statusCode) {
        if (statusCode < 100 || statusCode > 599) {
            return "unknown";
        }
        return (statusCode / 100) + "xx";
    }

    public static String statusClassFromResponse(Integer statusCode) {
        if (statusCode == null) {
            return "unknown";
        }
        return statusClass(statusCode);
    }

    /** Normalises the HTTP method to a low-cardinality token. */
    public static String methodLabel(String method) {
        if (method == null || method.isBlank()) {
            return METHOD_OTHER;
        }
        String upper = method.trim().toUpperCase(Locale.ROOT);
        if (KNOWN_METHODS.contains(upper)) {
            return upper;
        }
        // Reject free-form / smuggled method strings that could encode identifiers.
        if (!upper.matches("[A-Z]{1,16}")) {
            return METHOD_OTHER;
        }
        return METHOD_OTHER;
    }

    /**
     * Prefers the Spring MVC best-matching pattern; falls back to a sanitised path that collapses
     * path IDs. Never returns query strings or values that fail {@link #isForbiddenLabelValue}.
     */
    public static String routeTemplate(String bestMatchingPattern, String requestUri) {
        String candidate = firstNonBlank(bestMatchingPattern, requestUri);
        if (candidate == null) {
            return UNKNOWN_ROUTE;
        }
        candidate = stripQueryAndFragment(candidate);
        if (candidate.isEmpty()) {
            return ROOT_ROUTE;
        }
        if (looksLikePathPattern(candidate)) {
            String normalised = normalisePattern(candidate);
            return isForbiddenLabelValue(normalised) ? UNKNOWN_ROUTE : normalised;
        }
        String collapsed = collapsePathIds(candidate);
        return isForbiddenLabelValue(collapsed) ? UNKNOWN_ROUTE : collapsed;
    }

    /**
     * True when a proposed metric label value must not be emitted (NFR-037): account IDs, tokens,
     * vectors, aliases, report notes, raw UUIDs / long tokens, or otherwise high-cardinality text.
     */
    public static boolean isForbiddenLabelValue(String value) {
        if (value == null || value.isEmpty()) {
            return true;
        }
        if (value.length() > 128) {
            return true;
        }
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0 || value.indexOf('\0') >= 0) {
            return true;
        }
        if (BEARER_OR_TOKEN.matcher(value).matches()) {
            return true;
        }
        if (VECTOR_HINT.matcher(value).matches()) {
            return true;
        }
        if (REPORT_NOTE_HINT.matcher(value).matches()) {
            return true;
        }
        if (ALIAS_QUERY_HINT.matcher(value).matches()) {
            return true;
        }
        if (ACCOUNT_ID_HINT.matcher(value).matches()) {
            return true;
        }
        if (JWT_LIKE.matcher(value).matches()) {
            return true;
        }
        // Whole-value UUID or long opaque token.
        if (UUID_SEGMENT.matcher(value).matches()
                || LONG_HEX_TOKEN.matcher(value).matches()
                || LONG_NUMERIC_ID.matcher(value).matches()) {
            return true;
        }
        // Path still containing unsubstituted UUID / long id segments (raw path leakage).
        if (containsRawIdSegment(value) && !looksLikePathPattern(value)) {
            return true;
        }
        // Path pattern is allowed even if it contains {accountId} placeholder text.
        return false;
    }

    public static boolean containsRawIdSegment(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        for (String segment : path.split("/")) {
            if (segment.isEmpty() || segment.startsWith("{")) {
                continue;
            }
            if (UUID_SEGMENT.matcher(segment).matches()
                    || LONG_NUMERIC_ID.matcher(segment).matches()
                    || LONG_HEX_TOKEN.matcher(segment).matches()
                    || JWT_LIKE.matcher(segment).matches()) {
                return true;
            }
        }
        return false;
    }

    /** Collapses UUID / long-numeric / long-hex path segments to {@code {id}}. */
    public static String collapsePathIds(String path) {
        String cleaned = stripQueryAndFragment(path);
        if (cleaned == null || cleaned.isEmpty()) {
            return ROOT_ROUTE;
        }
        boolean absolute = cleaned.startsWith("/");
        String[] parts = cleaned.split("/");
        StringBuilder out = new StringBuilder(cleaned.length());
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            out.append('/');
            if (UUID_SEGMENT.matcher(part).matches()
                    || LONG_NUMERIC_ID.matcher(part).matches()
                    || LONG_HEX_TOKEN.matcher(part).matches()
                    || JWT_LIKE.matcher(part).matches()) {
                out.append("{id}");
            } else {
                out.append(part);
            }
        }
        if (out.length() == 0) {
            return absolute ? ROOT_ROUTE : UNKNOWN_ROUTE;
        }
        return out.toString();
    }

    static String stripQueryAndFragment(String path) {
        if (path == null) {
            return null;
        }
        int q = path.indexOf('?');
        int h = path.indexOf('#');
        int cut = path.length();
        if (q >= 0) {
            cut = Math.min(cut, q);
        }
        if (h >= 0) {
            cut = Math.min(cut, h);
        }
        return path.substring(0, cut);
    }

    private static boolean looksLikePathPattern(String path) {
        return path.indexOf('{') >= 0 && path.indexOf('}') > path.indexOf('{');
    }

    private static String normalisePattern(String pattern) {
        String p = stripQueryAndFragment(pattern);
        if (p == null || p.isEmpty()) {
            return ROOT_ROUTE;
        }
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        // Collapse accidental double slashes.
        while (p.contains("//")) {
            p = p.replace("//", "/");
        }
        return p;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a.trim();
        }
        if (b != null && !b.isBlank()) {
            return b.trim();
        }
        return null;
    }
}
