package org.oagi.score.gateway.http.api.mail.service;

import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationCommandService;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gets the refresh token of the SMTP OAuth2 access from the mail provider, by the authorization code flow with PKCE:
 * the administrator is sent to the sign-in page of the provider and comes back to the web application with a code,
 * which the server trades for the refresh token and stores. The client ID, the secret and the addresses are the
 * saved SMTP settings, never what the caller sends.
 */
@Service
public class SmtpOAuth2AuthorizationService {

    private static final Duration SIGN_IN_LIFETIME = Duration.ofMinutes(10);

    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired
    private ApplicationConfigurationQueryService configuration;

    @Autowired
    private ApplicationConfigurationCommandService commandService;

    @Autowired
    private SmtpOAuth2TokenClient tokenClient;

    /** A sign-in that has started and has not come back yet; it is kept in memory, so a restart cancels it. */
    private record PendingSignIn(UserId userId, String codeVerifier, String redirectUri, Instant expiresAt) {
    }

    private final Map<String, PendingSignIn> pending = new ConcurrentHashMap<>();

    /** @return the sign-in page of the provider to send the administrator to */
    public String start(ScoreUser requester, String redirectUri) {
        requireAdministrator(requester);
        requireWebAddress(redirectUri);

        SmtpConfiguration smtp = SmtpConfiguration.of(configuration, requester);
        String authorizationUrl = smtp.oauth2AuthorizationUrl();
        String clientId = smtp.oauth2ClientId();
        if (authorizationUrl.isBlank() || clientId.isBlank() || smtp.oauth2TokenUrl().isBlank()) {
            throw new IllegalArgumentException(
                    "The authorization URL, the token URL and the client ID have to be saved first.");
        }
        SmtpOAuth2TokenClient.requireHttpsUrl(authorizationUrl);

        pruneExpired();
        pending.values().removeIf(p -> p.userId().equals(requester.userId()));
        String state = randomToken();
        String codeVerifier = randomToken();
        pending.put(state, new PendingSignIn(requester.userId(), codeVerifier, redirectUri,
                Instant.now().plus(SIGN_IN_LIFETIME)));

        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put(PkceParameterNames.CODE_CHALLENGE, codeChallenge(codeVerifier));
        parameters.put(PkceParameterNames.CODE_CHALLENGE_METHOD, "S256");
        if (isGoogle(authorizationUrl)) {
            // Google issues a refresh token only to a request that asks for offline access, and only with a consent.
            parameters.put("access_type", "offline");
            parameters.put("prompt", "consent");
        }
        return OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(authorizationUrl.trim())
                .clientId(clientId.trim())
                .redirectUri(redirectUri)
                .scopes(new LinkedHashSet<>(Arrays.asList(smtp.oauth2Scope().split("\\s+"))))
                .state(state)
                .additionalParameters(parameters)
                .build()
                .getAuthorizationRequestUri();
    }

    /** Stores the refresh token for the code that the provider sent back. */
    public void complete(ScoreUser requester, String code, String state) {
        requireAdministrator(requester);
        PendingSignIn signIn = state == null ? null : pending.remove(state);
        if (code == null || code.isBlank() || signIn == null
                || signIn.expiresAt().isBefore(Instant.now()) || !signIn.userId().equals(requester.userId())) {
            throw new IllegalArgumentException("The sign-in has expired or is not the one that was started. Start it again.");
        }

        SmtpConfiguration smtp = SmtpConfiguration.of(configuration, requester);
        String refreshToken = tokenClient.exchangeAuthorizationCode(
                smtp.oauth2AuthorizationUrl(), smtp.oauth2TokenUrl(), smtp.oauth2ClientId(), smtp.oauth2ClientSecret(),
                smtp.oauth2Scope(), signIn.redirectUri(), code, state, signIn.codeVerifier(), smtp.timeouts());
        commandService.updateSmtpOAuth2RefreshToken(requester, refreshToken);
    }

    private void pruneExpired() {
        Instant now = Instant.now();
        pending.values().removeIf(p -> p.expiresAt().isBefore(now));
    }

    private static void requireAdministrator(ScoreUser requester) {
        if (!requester.isAdministrator()) {
            throw new AccessControlException(requester);
        }
    }

    /** Where the provider sends the administrator back to: the web application, so an http or https address. */
    private static void requireWebAddress(String redirectUri) {
        URI uri;
        try {
            uri = URI.create(redirectUri == null ? "" : redirectUri.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("The redirect URI is not a valid URL.", e);
        }
        boolean web = "https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme());
        if (!web || uri.getHost() == null || uri.getFragment() != null) {
            throw new IllegalArgumentException("The redirect URI must be an http or https address.");
        }
    }

    private static boolean isGoogle(String authorizationUrl) {
        String host = URI.create(authorizationUrl.trim()).getHost();
        return host != null && (host.equals("google.com") || host.endsWith(".google.com"));
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String codeChallenge(String codeVerifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
