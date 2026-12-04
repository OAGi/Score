package org.oagi.score.gateway.http.api.mail.service;

import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** What the SMTP settings turn into: the timeouts, the TLS options, and the authentication methods. */
class MailServiceSmtpSessionTest {

    private final ScoreUser requester = new ScoreUser(null, "u", "U", "u@example.com", false, List.of());
    private final Map<String, String> settings = new HashMap<>();
    private final SmtpOAuth2TokenClient tokenClient = mock(SmtpOAuth2TokenClient.class);
    private MailService mailService;

    @BeforeEach
    void setUp() {
        ApplicationConfigurationQueryService configuration = mock(ApplicationConfigurationQueryService.class);
        when(configuration.getProperty(any(), any())).thenAnswer(i -> settings.get(i.<String>getArgument(1)));
        when(configuration.getBooleanProperty(any(), any(), anyBoolean())).thenAnswer(i -> {
            String v = settings.get(i.<String>getArgument(1));
            return v == null ? i.<Boolean>getArgument(2) : Boolean.parseBoolean(v);
        });
        when(configuration.getIntProperty(any(), any(), anyInt())).thenAnswer(i -> {
            String v = settings.get(i.<String>getArgument(1));
            return v == null ? i.<Integer>getArgument(2) : Integer.parseInt(v);
        });
        mailService = new MailService();
        ReflectionTestUtils.setField(mailService, "applicationConfigurationService", configuration);
        ReflectionTestUtils.setField(mailService, "oauth2TokenClient", tokenClient);
        settings.put("score.mail.smtp.host", "smtp.example.com");
        settings.put("score.mail.smtp.auth", "true");
        settings.put("score.mail.smtp.auth.method", "Password");
        settings.put("score.mail.smtp.auth.username", "mailer");
        settings.put("score.mail.smtp.auth.password", "pw");
    }

    private String prop(Session session, String name) {
        Object value = session.getProperties().get(name);
        return value == null ? null : value.toString();
    }

    private PasswordAuthentication credentials(Session session) throws Exception {
        return session.requestPasswordAuthentication(InetAddress.getLoopbackAddress(), 25, "smtp", "", "");
    }

    @Test
    void timeoutsDefaultSoThatAnUnresponsiveServerDoesNotHoldARequestForEver() {
        Session session = mailService.createSession(requester);

        assertEquals("10000", prop(session, "mail.smtp.connectiontimeout"));
        assertEquals("30000", prop(session, "mail.smtp.timeout"));
        assertEquals("30000", prop(session, "mail.smtp.writetimeout"));
    }

    @Test
    void configuredTimeoutsAreInSeconds() {
        settings.put("score.mail.smtp.connection-timeout", "5");
        settings.put("score.mail.smtp.read-timeout", "60");
        settings.put("score.mail.smtp.write-timeout", "45");

        Session session = mailService.createSession(requester);

        assertEquals("5000", prop(session, "mail.smtp.connectiontimeout"));
        assertEquals("60000", prop(session, "mail.smtp.timeout"));
        assertEquals("45000", prop(session, "mail.smtp.writetimeout"));
    }

    @Test
    void tlsOptionsArePassedOnAndTheServerIdentityIsCheckedByDefault() {
        assertEquals("true", prop(mailService.createSession(requester), "mail.smtp.ssl.checkserveridentity"));
        assertNull(prop(mailService.createSession(requester), "mail.smtp.ssl.trust"));

        settings.put("score.mail.smtp.ssl.protocols", " TLSv1.2 TLSv1.3 ");
        settings.put("score.mail.smtp.ssl.trust", "*");
        settings.put("score.mail.smtp.ssl.check-server-identity", "false");
        Session session = mailService.createSession(requester);

        assertEquals("TLSv1.2 TLSv1.3", prop(session, "mail.smtp.ssl.protocols"));
        assertEquals("*", prop(session, "mail.smtp.ssl.trust"));
        assertEquals("false", prop(session, "mail.smtp.ssl.checkserveridentity"));
    }

    @Test
    void theConfiguredFromAddressIsTheEnvelopeSender() {
        assertNull(prop(mailService.createSession(requester), "mail.smtp.from"));

        settings.put("score.mail.smtp.from", " noreply@example.com ");

        assertEquals("noreply@example.com", prop(mailService.createSession(requester), "mail.smtp.from"));
    }

    @Test
    void passwordAuthenticationUsesTheUsernameAndPassword() throws Exception {
        Session session = mailService.createSession(requester);

        assertNull(prop(session, "mail.smtp.auth.mechanisms"));
        assertEquals("mailer", credentials(session).getUserName());
        assertEquals("pw", credentials(session).getPassword());
    }

    @Test
    void withoutAuthenticationNoAuthMethodIsNeeded() {
        settings.put("score.mail.smtp.auth", "false");
        settings.put("score.mail.smtp.auth.method", "");

        Session session = mailService.createSession(requester);

        assertEquals("false", prop(session, "mail.smtp.auth"));
        assertNull(session.getProperties().get("mail.smtp.auth.mechanisms"));
    }

    @Test
    void anUnknownAuthMethodIsRefused() {
        settings.put("score.mail.smtp.auth.method", "Kerberos");

        assertThrows(IllegalStateException.class, () -> mailService.createSession(requester));
    }

    @Test
    void oauth2AuthenticatesWithTheAccessTokenOfTheMailbox() throws Exception {
        settings.put("score.mail.smtp.auth.method", "OAuth2");
        settings.put("score.mail.smtp.oauth2.token-url", "https://login.example.com/token");
        settings.put("score.mail.smtp.oauth2.client-id", "cid");
        settings.put("score.mail.smtp.oauth2.client-secret", "sec");
        settings.put("score.mail.smtp.oauth2.refresh-token", "rt");
        settings.put("score.mail.smtp.oauth2.scope", "mail.send");
        when(tokenClient.getAccessToken(eq("https://login.example.com/token"), eq("cid"), eq("sec"), eq("rt"), eq("mail.send"), any()))
                .thenReturn("access-token");

        Session session = mailService.createSession(requester);

        assertEquals("XOAUTH2", prop(session, "mail.smtp.auth.mechanisms"));
        assertEquals("false", prop(session, "mail.smtp.auth.xoauth2.disable"));
        assertEquals("mailer", credentials(session).getUserName());
        assertEquals("access-token", credentials(session).getPassword());
    }

    @Test
    void theTokenIsRequestedWithTheTimeoutsOfTheSettings() {
        settings.put("score.mail.smtp.auth.method", "OAuth2");
        settings.put("score.mail.smtp.oauth2.token-url", "https://login.example.com/token");
        settings.put("score.mail.smtp.oauth2.client-id", "cid");
        settings.put("score.mail.smtp.connection-timeout", "3");
        settings.put("score.mail.smtp.read-timeout", "7");
        when(tokenClient.getAccessToken(any(), any(), any(), any(), any(), any())).thenReturn("t");

        mailService.createSession(requester);

        verify(tokenClient).getAccessToken(any(), any(), any(), any(), any(), eq(new SmtpTimeouts(3, 7, 30)));
    }

    @Test
    void oauth2NeedsTheMailbox() {
        settings.put("score.mail.smtp.auth.method", "OAuth2");
        settings.put("score.mail.smtp.auth.username", "");

        assertThrows(IllegalStateException.class, () -> mailService.createSession(requester));
    }
}
