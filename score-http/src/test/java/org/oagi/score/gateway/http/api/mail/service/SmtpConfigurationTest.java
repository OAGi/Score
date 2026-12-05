package org.oagi.score.gateway.http.api.mail.service;

import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/** The JavaMail properties that the saved SMTP settings turn into. */
class SmtpConfigurationTest {

    private static SmtpConfiguration configuration(String authMethod, String sslProtocols, String sslTrust, String from) {
        return new SmtpConfiguration("smtp.example.com", 587, true, false, true, new SmtpTimeouts(3, 7, 9),
                sslProtocols, sslTrust, true, from, authMethod, "mailer", "pw-secret",
                "https://login.example.com/authorize", "https://login.example.com/token", "cid", "client-secret",
                "refresh-secret", "scope");
    }

    private static String value(Properties properties, String name) {
        Object value = properties.get(name);
        return value == null ? null : value.toString();
    }

    @Test
    void theConnectionTheTimeoutsInMillisecondsAndTheTlsOptionsArePassedOn() {
        Properties p = configuration("Password", "TLSv1.2 TLSv1.3", "*", "").toProperties();

        assertEquals("smtp.example.com", value(p, "mail.smtp.host"));
        assertEquals("587", value(p, "mail.smtp.port"));
        assertEquals("true", value(p, "mail.smtp.auth"));
        assertEquals("false", value(p, "mail.smtp.ssl.enable"));
        assertEquals("true", value(p, "mail.smtp.starttls.enable"));
        assertEquals("3000", value(p, "mail.smtp.connectiontimeout"));
        assertEquals("7000", value(p, "mail.smtp.timeout"));
        assertEquals("9000", value(p, "mail.smtp.writetimeout"));
        assertEquals("TLSv1.2 TLSv1.3", value(p, "mail.smtp.ssl.protocols"));
        assertEquals("*", value(p, "mail.smtp.ssl.trust"));
        assertEquals("true", value(p, "mail.smtp.ssl.checkserveridentity"));
    }

    @Test
    void anOptionThatIsNotSetIsLeftOut() {
        Properties p = configuration("Password", "", "", "").toProperties();

        for (String name : new String[]{"mail.smtp.ssl.protocols", "mail.smtp.ssl.trust", "mail.smtp.from",
                "mail.smtp.auth.mechanisms", "mail.smtp.auth.xoauth2.disable"}) {
            assertNull(p.get(name), name);
        }
    }

    @Test
    void theFromAddressIsTheEnvelopeSender() {
        assertEquals("noreply@example.com", value(configuration("Password", "", "", "noreply@example.com").toProperties(),
                "mail.smtp.from"));
    }

    @Test
    void onlyOAuth2WithAuthenticationUsesXoauth2() {
        Properties oauth = configuration("OAuth2", "", "", "").toProperties();
        assertEquals("XOAUTH2", value(oauth, "mail.smtp.auth.mechanisms"));
        assertEquals("false", value(oauth, "mail.smtp.auth.xoauth2.disable"));

        SmtpConfiguration withoutAuth = new SmtpConfiguration("h", 25, false, false, false, SmtpTimeouts.DEFAULTS,
                "", "", true, "", "OAuth2", "", "", "", "", "", "", "", "");
        assertNull(withoutAuth.toProperties().get("mail.smtp.auth.mechanisms"));
    }

    @Test
    void thePropertiesAndTheTextOfTheConfigurationHoldNoSecret() {
        SmtpConfiguration smtp = configuration("OAuth2", "", "", "");

        String shown = smtp.toProperties().toString() + smtp;

        for (String secret : new String[]{"pw-secret", "client-secret", "refresh-secret"}) {
            assertFalse(shown.contains(secret), secret);
        }
    }

    @Test
    void theAuthenticationMethodsAreRecognizedExactly() {
        assertTrue(configuration("Password", "", "", "").isPassword());
        assertTrue(configuration("OAuth2", "", "", "").isOAuth2());
        assertFalse(configuration("oauth2", "", "", "").isOAuth2());
        assertFalse(configuration("", "", "", "").isPassword());
    }
}
