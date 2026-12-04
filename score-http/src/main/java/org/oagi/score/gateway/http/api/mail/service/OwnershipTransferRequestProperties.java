package org.oagi.score.gateway.http.api.mail.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * What a request to transfer the ownership of a BIE, a BIE Package or a core component can be told, under
 * {@code score.ownership-transfer-request}. The value written here is the default; {@code application.yml} says it again with what it
 * does.
 */
@Component
@ConfigurationProperties("score.ownership-transfer-request")
public class OwnershipTransferRequestProperties {

    /** How long the link in the mail of a request is valid. After that the request is gone, and the one who asked asks again. */
    private Duration validity = Duration.ofDays(3);

    public Duration getValidity() {
        return validity;
    }

    public void setValidity(Duration validity) {
        this.validity = validity;
    }
}
