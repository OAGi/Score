package org.oagi.score.gateway.http.api.mail.service;

import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.common.model.ScoreUser;

import java.util.Properties;

/**
 * The SMTP settings of the application, as they are saved, in one place: what the mail session needs ({@link #toProperties()}),
 * and the secrets and the OAuth2 settings that the authentication and the sign-in at the mail provider need.
 * A setting that is not saved has the default of the JavaMail protocol, except for the timeouts, which have the defaults of
 * {@link SmtpTimeouts}.
 */
public record SmtpConfiguration(
        String host,
        int port,
        boolean auth,
        boolean sslEnable,
        boolean startTlsEnable,
        SmtpTimeouts timeouts,
        String sslProtocols,
        String sslTrust,
        boolean checkServerIdentity,
        String fromAddress,
        String authMethod,
        String authUsername,
        String authPassword,
        String oauth2AuthorizationUrl,
        String oauth2TokenUrl,
        String oauth2ClientId,
        String oauth2ClientSecret,
        String oauth2RefreshToken,
        String oauth2Scope) {

    public static final String PASSWORD = "Password";
    public static final String OAUTH2 = "OAuth2";

    public static SmtpConfiguration of(ApplicationConfigurationQueryService configuration, ScoreUser requester) {
        boolean sslEnable = configuration.getBooleanProperty(requester, "score.mail.smtp.ssl.enable", false);
        boolean startTlsEnable = configuration.getBooleanProperty(requester, "score.mail.smtp.starttls.enable", true);
        return new SmtpConfiguration(
                text(configuration, requester, "host"),
                configuration.getIntProperty(requester, "score.mail.smtp.port", startTlsEnable ? 587 : (sslEnable ? 465 : 25)),
                configuration.getBooleanProperty(requester, "score.mail.smtp.auth", true),
                sslEnable,
                startTlsEnable,
                SmtpTimeouts.of(configuration, requester),
                text(configuration, requester, "ssl.protocols"),
                text(configuration, requester, "ssl.trust"),
                configuration.getBooleanProperty(requester, "score.mail.smtp.ssl.check-server-identity", true),
                text(configuration, requester, "from"),
                text(configuration, requester, "auth.method"),
                text(configuration, requester, "auth.username"),
                text(configuration, requester, "auth.password"),
                text(configuration, requester, "oauth2.authorization-url"),
                text(configuration, requester, "oauth2.token-url"),
                text(configuration, requester, "oauth2.client-id"),
                text(configuration, requester, "oauth2.client-secret"),
                text(configuration, requester, "oauth2.refresh-token"),
                text(configuration, requester, "oauth2.scope"));
    }

    /** Whether a mail server is configured, which a deployment without one normally is not. Reads that one setting only. */
    public static boolean isHostConfigured(ApplicationConfigurationQueryService configuration, ScoreUser requester) {
        return !text(configuration, requester, "host").isBlank();
    }

    private static String text(ApplicationConfigurationQueryService configuration, ScoreUser requester, String name) {
        String value = configuration.getProperty(requester, "score.mail.smtp." + name);
        return value == null ? "" : value.trim();
    }

    public boolean hasHost() {
        return !host.isBlank();
    }

    public boolean isPassword() {
        return PASSWORD.equals(authMethod);
    }

    public boolean isOAuth2() {
        return OAUTH2.equals(authMethod);
    }

    /** The properties of the JavaMail session. They do not hold a secret: the authentication gives it separately. */
    public Properties toProperties() {
        Properties props = new Properties();
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", port);
        props.put("mail.smtp.auth", auth);
        props.put("mail.smtp.ssl.enable", sslEnable);
        props.put("mail.smtp.starttls.enable", startTlsEnable);

        props.put("mail.smtp.connectiontimeout", timeouts.connectionSeconds() * 1000);
        props.put("mail.smtp.timeout", timeouts.readSeconds() * 1000);
        props.put("mail.smtp.writetimeout", timeouts.writeSeconds() * 1000);

        if (!sslProtocols.isBlank()) {
            props.put("mail.smtp.ssl.protocols", sslProtocols);
        }
        if (!sslTrust.isBlank()) {
            props.put("mail.smtp.ssl.trust", sslTrust);
        }
        props.put("mail.smtp.ssl.checkserveridentity", checkServerIdentity);

        if (!fromAddress.isBlank()) {
            // The address the server accepts mail from, also for the bounces.
            props.put("mail.smtp.from", fromAddress);
        }
        if (auth && isOAuth2()) {
            props.put("mail.smtp.auth.mechanisms", "XOAUTH2");
            props.put("mail.smtp.auth.xoauth2.disable", false);
        }
        return props;
    }

    /** Without the secrets, so that logging it does not show them. */
    @Override
    public String toString() {
        return "SmtpConfiguration[host=" + host + ", port=" + port + ", auth=" + auth + ", authMethod=" + authMethod + "]";
    }
}
