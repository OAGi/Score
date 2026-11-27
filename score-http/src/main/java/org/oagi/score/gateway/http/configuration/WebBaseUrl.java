package org.oagi.score.gateway.http.configuration;

/**
 * The address users open the web application at, which the server needs to build the links in the e-mails it sends and
 * the address it sends users back to. It is set by {@code score.web-base-url} ({@code SCORE_WEB_BASE_URL}); the GitHub
 * integration may have its own {@code score.integration.github.web-base-url}, which wins for the GitHub integration.
 * Whichever of the two is set is used by the other when that has none.
 */
public final class WebBaseUrl {

    public static final String DEFAULT = "http://localhost:4200";

    private WebBaseUrl() {
    }

    /** The first candidate that is set, without a trailing slash, or the default when none is. */
    public static String resolve(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return stripTrailingSlashes(candidate.trim());
            }
        }
        return DEFAULT;
    }

    private static String stripTrailingSlashes(String url) {
        int end = url.length();
        while (end > 0 && url.charAt(end - 1) == '/') {
            end--;
        }
        return url.substring(0, end);
    }
}
