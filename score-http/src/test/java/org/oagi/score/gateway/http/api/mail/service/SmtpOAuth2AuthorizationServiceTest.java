package org.oagi.score.gateway.http.api.mail.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationCommandService;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** The sign-in that gets the refresh token: what is asked of the provider, and who can finish it. */
class SmtpOAuth2AuthorizationServiceTest {

    private static final String REDIRECT = "https://cc.example.com/settings/application_settings/smtp";

    private final ScoreUser admin = new ScoreUser(new UserId(BigInteger.ONE), "admin", "Admin",
            "admin@example.com", true, List.of(ScoreRole.ADMINISTRATOR));
    private final ScoreUser otherAdmin = new ScoreUser(new UserId(BigInteger.TWO), "admin2", "Admin 2",
            "admin2@example.com", true, List.of(ScoreRole.ADMINISTRATOR));
    private final ScoreUser endUser = new ScoreUser(new UserId(BigInteger.TEN), "tester", "Tester",
            "tester@example.com", false, List.of(ScoreRole.END_USER));

    private final Map<String, String> settings = new HashMap<>();
    private SmtpOAuth2TokenClient tokenClient;
    private ApplicationConfigurationCommandService commandService;
    private SmtpOAuth2AuthorizationService service;

    @BeforeEach
    void setUp() {
        ApplicationConfigurationQueryService configuration = mock(ApplicationConfigurationQueryService.class);
        when(configuration.getProperty(any(), any())).thenAnswer(i -> settings.get(i.<String>getArgument(1)));
        tokenClient = mock(SmtpOAuth2TokenClient.class);
        commandService = mock(ApplicationConfigurationCommandService.class);
        service = new SmtpOAuth2AuthorizationService();
        ReflectionTestUtils.setField(service, "configuration", configuration);
        ReflectionTestUtils.setField(service, "commandService", commandService);
        ReflectionTestUtils.setField(service, "tokenClient", tokenClient);

        settings.put("score.mail.smtp.oauth2.authorization-url", "https://login.example.com/authorize");
        settings.put("score.mail.smtp.oauth2.token-url", "https://login.example.com/token");
        settings.put("score.mail.smtp.oauth2.client-id", "cid");
        settings.put("score.mail.smtp.oauth2.client-secret", "sec");
        settings.put("score.mail.smtp.oauth2.scope", "mail.send offline_access");
    }

    private Map<String, String> query(String url) {
        Map<String, String> q = new HashMap<>();
        UriComponentsBuilder.fromUriString(url).build().getQueryParams()
                .forEach((k, v) -> q.put(k, java.net.URLDecoder.decode(v.get(0), StandardCharsets.UTF_8)));
        return q;
    }

    private String state(String url) {
        return query(url).get("state");
    }

    @Test
    void theSignInAsksForTheCodeWithTheSavedClientAndAPkceChallenge() throws Exception {
        String url = service.start(admin, REDIRECT);

        assertTrue(url.startsWith("https://login.example.com/authorize?"), url);
        Map<String, String> q = query(url);
        assertEquals("code", q.get("response_type"));
        assertEquals("cid", q.get("client_id"));
        assertEquals(REDIRECT, q.get("redirect_uri"));
        assertEquals("mail.send offline_access", q.get("scope"));
        assertEquals("S256", q.get("code_challenge_method"));
        assertNotNull(q.get("state"));
        assertNull(q.get("access_type"));
        assertFalse(url.contains("sec"), "The client secret is not sent to the browser: " + url);

        // The verifier stays on the server, and the challenge is its S256 hash.
        service.complete(admin, "the-code", q.get("state"));
        var verifier = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(tokenClient).exchangeAuthorizationCode(any(), any(), any(), any(), any(), any(), any(), any(), verifier.capture(), any());
        String expected = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getValue().getBytes(StandardCharsets.US_ASCII)));
        assertEquals(expected, q.get("code_challenge"));
    }

    @Test
    void googleIsAskedForOfflineAccessWithAConsent() {
        settings.put("score.mail.smtp.oauth2.authorization-url", "https://accounts.google.com/o/oauth2/v2/auth");

        Map<String, String> q = query(service.start(admin, REDIRECT));

        assertEquals("offline", q.get("access_type"));
        assertEquals("consent", q.get("prompt"));
    }

    @Test
    void theRefreshTokenIsStoredForTheCodeOfTheSignInThatWasStarted() {
        when(tokenClient.exchangeAuthorizationCode(eq("https://login.example.com/authorize"),
                eq("https://login.example.com/token"), eq("cid"), eq("sec"), eq("mail.send offline_access"),
                eq(REDIRECT), eq("the-code"), any(), any(), any())).thenReturn("refresh-1");

        service.complete(admin, "the-code", state(service.start(admin, REDIRECT)));

        verify(commandService).updateSmtpOAuth2RefreshToken(admin, "refresh-1");
    }

    @Test
    void aSignInCanBeFinishedOnlyOnce() {
        String state = state(service.start(admin, REDIRECT));
        when(tokenClient.exchangeAuthorizationCode(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn("r");
        service.complete(admin, "c", state);

        assertThrows(IllegalArgumentException.class, () -> service.complete(admin, "c", state));
    }

    @Test
    void aStateThatWasNotIssuedOrBelongsToAnotherAdministratorIsRefused() {
        String state = state(service.start(admin, REDIRECT));

        assertThrows(IllegalArgumentException.class, () -> service.complete(admin, "c", "forged"));
        assertThrows(IllegalArgumentException.class, () -> service.complete(admin, "c", null));
        assertThrows(IllegalArgumentException.class, () -> service.complete(otherAdmin, "c", state));
        verifyNoInteractions(tokenClient);
        verifyNoInteractions(commandService);
    }

    @Test
    void anExpiredSignInIsRefused() {
        String state = state(service.start(admin, REDIRECT));
        ((Map<?, ?>) ReflectionTestUtils.getField(service, "pending")).clear();

        assertThrows(IllegalArgumentException.class, () -> service.complete(admin, "c", state));
    }

    @Test
    void startingAgainReplacesTheEarlierSignInOfTheAdministrator() {
        String first = state(service.start(admin, REDIRECT));
        service.start(admin, REDIRECT);

        assertThrows(IllegalArgumentException.class, () -> service.complete(admin, "c", first));
    }

    @Test
    void onlyAnAdministratorCanStartOrFinish() {
        assertThrows(AccessControlException.class, () -> service.start(endUser, REDIRECT));
        assertThrows(AccessControlException.class, () -> service.complete(endUser, "c", "s"));
    }

    @Test
    void theSettingsHaveToBeSavedFirstAndTheAddressesHaveToBeHttps() {
        settings.put("score.mail.smtp.oauth2.client-id", "");
        assertThrows(IllegalArgumentException.class, () -> service.start(admin, REDIRECT));

        settings.put("score.mail.smtp.oauth2.client-id", "cid");
        settings.put("score.mail.smtp.oauth2.authorization-url", "http://login.example.com/authorize");
        assertThrows(IllegalArgumentException.class, () -> service.start(admin, REDIRECT));

        settings.put("score.mail.smtp.oauth2.authorization-url", "https://login.example.com/authorize");
        for (String redirect : new String[]{null, "", "javascript:alert(1)", "/relative", "https://x/#frag"}) {
            assertThrows(IllegalArgumentException.class, () -> service.start(admin, redirect), String.valueOf(redirect));
        }
        assertDoesNotThrow(() -> service.start(admin, "http://localhost:4200/settings/application_settings/smtp"));
    }
}
