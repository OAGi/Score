package org.oagi.score.gateway.http.api.mail.service;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.OAuth2ClientCredentialsGrantRequest;
import org.springframework.security.oauth2.client.endpoint.OAuth2RefreshTokenGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.RestClientRefreshTokenTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponse;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gets the OAuth 2.0 access token that SMTP authenticates with (XOAUTH2), from the token endpoint of the mail provider.
 * The token request itself is Spring Security's: the refresh token grant is used when a refresh token is configured,
 * the client credentials grant otherwise. A token is kept until shortly before it expires, so that a mail does not
 * ask the provider for one every time.
 */
@Component
public class SmtpOAuth2TokenClient {

    private static final Duration EXPIRY_MARGIN = Duration.ofSeconds(60);

    /** The three requests of the token endpoint, made with the timeouts of the SMTP settings. */
    private record Clients(OAuth2AccessTokenResponseClient<OAuth2ClientCredentialsGrantRequest> clientCredentials,
                           OAuth2AccessTokenResponseClient<OAuth2RefreshTokenGrantRequest> refreshToken,
                           OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> authorizationCode) {
    }

    private record TimeoutKey(int connectionSeconds, int readSeconds) {
    }

    private final Map<TimeoutKey, Clients> clients = new ConcurrentHashMap<>();

    private record CachedToken(int key, String value, Instant expiresAt) {
    }

    private volatile CachedToken cached;

    private Clients clients(SmtpTimeouts timeouts) {
        return clients.computeIfAbsent(new TimeoutKey(timeouts.connectionSeconds(), timeouts.readSeconds()), key -> {
            // Without timeouts an unresponsive token endpoint would hold the request that sends the mail.
            HttpClient httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(key.connectionSeconds())).build();
            JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
            requestFactory.setReadTimeout(Duration.ofSeconds(key.readSeconds()));
            OAuth2ErrorResponseErrorHandler errorHandler = new OAuth2ErrorResponseErrorHandler();
            RestClient restClient = RestClient.builder()
                    .requestFactory(requestFactory)
                    .configureMessageConverters(converters ->
                            converters.addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                    // The OAuth2 error body of a refusal becomes an OAuth2AuthorizationException.
                    .defaultStatusHandler(HttpStatusCode::isError,
                            (request, response) -> errorHandler.handleError(request.getURI(), request.getMethod(), response))
                    .build();

            RestClientClientCredentialsTokenResponseClient credentials = new RestClientClientCredentialsTokenResponseClient();
            credentials.setRestClient(restClient);
            RestClientRefreshTokenTokenResponseClient refresh = new RestClientRefreshTokenTokenResponseClient();
            refresh.setRestClient(restClient);
            RestClientAuthorizationCodeTokenResponseClient authorizationCode = new RestClientAuthorizationCodeTokenResponseClient();
            authorizationCode.setRestClient(restClient);
            return new Clients(credentials, refresh, authorizationCode);
        });
    }

    /** The token endpoint is called with the client secret, so it must be an https address. */
    public static void requireHttpsUrl(String tokenUrl) {
        URI uri;
        try {
            uri = URI.create(tokenUrl == null ? "" : tokenUrl.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("The OAuth2 token URL is not a valid URL.", e);
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
            throw new IllegalArgumentException("The OAuth2 token URL must be an https URL.");
        }
    }

    public String getAccessToken(String tokenUrl, String clientId, String clientSecret,
                                 String refreshToken, String scope, SmtpTimeouts timeouts) {
        if (isBlank(tokenUrl) || isBlank(clientId)) {
            throw new IllegalStateException("The OAuth2 token URL and the client ID are required for OAuth2 authentication.");
        }
        int key = Objects.hash(tokenUrl, clientId, clientSecret, refreshToken, scope);
        CachedToken token = cached;
        if (token != null && token.key() == key && Instant.now().isBefore(token.expiresAt())) {
            return token.value();
        }

        ClientRegistration registration = registration(tokenUrl, clientId, clientSecret, scope)
                // Spring only reads the client and the token URI of the registration for either grant.
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .build();

        OAuth2AccessTokenResponse response;
        try {
            response = isBlank(refreshToken)
                    ? clients(timeouts).clientCredentials().getTokenResponse(new OAuth2ClientCredentialsGrantRequest(registration))
                    : clients(timeouts).refreshToken().getTokenResponse(new OAuth2RefreshTokenGrantRequest(registration,
                    // The access token is only the one that has expired, so it is not read.
                    new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "expired",
                            Instant.now().minusSeconds(120), Instant.now().minusSeconds(60)),
                    new OAuth2RefreshToken(refreshToken, null), scopes(scope)));
        } catch (OAuth2AuthorizationException e) {
            throw refusal("request", e);
        } catch (RestClientException e) {
            throw new IllegalStateException("The OAuth2 token endpoint cannot be reached: " + e.getMessage(), e);
        }

        OAuth2AccessToken accessToken = response.getAccessToken();
        Instant expiresAt = accessToken.getExpiresAt() != null
                ? accessToken.getExpiresAt() : Instant.now().plus(Duration.ofMinutes(5));
        cached = new CachedToken(key, accessToken.getTokenValue(), expiresAt.minus(EXPIRY_MARGIN));
        return accessToken.getTokenValue();
    }

    private static ClientRegistration.Builder registration(String tokenUrl, String clientId, String clientSecret, String scope) {
        return ClientRegistration.withRegistrationId("smtp")
                .clientId(clientId.trim())
                .clientSecret(isBlank(clientSecret) ? null : clientSecret)
                .clientAuthenticationMethod(isBlank(clientSecret)
                        ? ClientAuthenticationMethod.NONE : ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .scope(scopes(scope))
                .tokenUri(tokenUrl.trim());
    }

    /**
     * Trades the code that the provider gave back after the administrator signed in for the refresh token, with the
     * PKCE verifier of that sign-in. Spring Security makes the request.
     *
     * @return the refresh token the provider issued
     */
    public String exchangeAuthorizationCode(String authorizationUrl, String tokenUrl, String clientId, String clientSecret,
                                            String scope, String redirectUri, String code, String state, String codeVerifier,
                                            SmtpTimeouts timeouts) {
        ClientRegistration registration = registration(tokenUrl, clientId, clientSecret, scope)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationUri(authorizationUrl.trim())
                .redirectUri(redirectUri)
                .build();
        OAuth2AuthorizationRequest authorizationRequest = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(authorizationUrl.trim())
                .clientId(registration.getClientId())
                .redirectUri(redirectUri)
                .scopes(scopes(scope))
                .state(state)
                .attributes(Map.of(PkceParameterNames.CODE_VERIFIER, codeVerifier))
                .build();
        OAuth2AuthorizationResponse authorizationResponse = OAuth2AuthorizationResponse.success(code)
                .redirectUri(redirectUri)
                .state(state)
                .build();

        OAuth2AccessTokenResponse response;
        try {
            response = clients(timeouts).authorizationCode().getTokenResponse(new OAuth2AuthorizationCodeGrantRequest(registration,
                    new OAuth2AuthorizationExchange(authorizationRequest, authorizationResponse)));
        } catch (OAuth2AuthorizationException e) {
            throw refusal("code", e);
        } catch (RestClientException e) {
            throw new IllegalStateException("The OAuth2 token endpoint cannot be reached: " + e.getMessage(), e);
        }
        if (response.getRefreshToken() == null || response.getRefreshToken().getTokenValue().isBlank()) {
            throw new IllegalStateException("The provider did not issue a refresh token. Remove the access that this "
                    + "application was given in the account of the provider, and authorize again.");
        }
        return response.getRefreshToken().getTokenValue();
    }

    /**
     * What went wrong, for the administrator. Spring Security reports a failure to reach the endpoint or to read its answer
     * (a timeout, a connection that is refused, a body that is not a token) with the same error code as a bad answer, which
     * is not a refusal of the provider. Only the error code is shown, as the description may echo what was sent.
     */
    private static IllegalStateException refusal(String what, OAuth2AuthorizationException e) {
        String code = e.getError().getErrorCode();
        if ("invalid_token_response".equals(code)) {
            return new IllegalStateException("The OAuth2 token endpoint cannot be reached, or did not answer with a token.", e);
        }
        return new IllegalStateException("The OAuth2 token endpoint refused the " + what + " (" + code + ").", e);
    }

    private static Set<String> scopes(String scope) {
        return isBlank(scope) ? Set.of() : new LinkedHashSet<>(Arrays.asList(scope.trim().split("\\s+")));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
