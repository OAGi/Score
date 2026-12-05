package org.oagi.score.gateway.http.api.mail.service;

import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.common.model.ScoreUser;

/**
 * The timeouts of the SMTP settings, in seconds. A timeout that is not set (0) is the default one, so that an unresponsive
 * server does not hold a request for ever. The connection and the read timeouts also apply to the token endpoint of the
 * OAuth2 provider, which the mail depends on.
 */
public record SmtpTimeouts(int connectionSeconds, int readSeconds, int writeSeconds) {

    public static final SmtpTimeouts DEFAULTS = new SmtpTimeouts(10, 30, 30);

    public static SmtpTimeouts of(ApplicationConfigurationQueryService configuration, ScoreUser requester) {
        return new SmtpTimeouts(
                positiveOrDefault(configuration.getIntProperty(requester, "score.mail.smtp.connection-timeout", 0),
                        DEFAULTS.connectionSeconds()),
                positiveOrDefault(configuration.getIntProperty(requester, "score.mail.smtp.read-timeout", 0),
                        DEFAULTS.readSeconds()),
                positiveOrDefault(configuration.getIntProperty(requester, "score.mail.smtp.write-timeout", 0),
                        DEFAULTS.writeSeconds()));
    }

    private static int positiveOrDefault(int value, int defaultValue) {
        return value > 0 ? value : defaultValue;
    }
}
