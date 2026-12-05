package org.oagi.score.gateway.http.api.mail.service;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code score.ownership-transfer-request.validity} of {@code application.yml}: 3 days unless it is set, in the way of the other durations. */
class OwnershipTransferRequestPropertiesTest {

    private static OwnershipTransferRequestProperties bound(Map<String, String> source) {
        return new Binder(new MapConfigurationPropertySource(source))
                .bind("score.ownership-transfer-request", OwnershipTransferRequestProperties.class)
                .orElseGet(OwnershipTransferRequestProperties::new);
    }

    @Test
    void theRequestIsValidForThreeDaysUnlessItIsSet() {
        assertThat(new OwnershipTransferRequestProperties().getValidity()).isEqualTo(Duration.ofDays(3));
        assertThat(bound(Map.of()).getValidity()).isEqualTo(Duration.ofDays(3));
    }

    @Test
    void theTimeIsReadAsAnIso8601DurationAsTheOtherDurationsOfTheApplicationAre() {
        assertThat(bound(Map.of("score.ownership-transfer-request.validity", "P3D")).getValidity()).isEqualTo(Duration.ofDays(3));
        assertThat(bound(Map.of("score.ownership-transfer-request.validity", "PT12H")).getValidity()).isEqualTo(Duration.ofHours(12));
        assertThat(bound(Map.of("score.ownership-transfer-request.validity", "P1D")).getValidity()).isEqualTo(Duration.ofDays(1));
    }

    @Test
    void theApplicationYmlHasTheDefaultOfTheClass() throws Exception {
        String yml = new String(getClass().getResourceAsStream("/application.yml").readAllBytes());

        assertThat(yml).contains("ownership-transfer-request:")
                .contains("validity: ${SCORE_OWNERSHIP_TRANSFER_REQUEST_VALIDITY:P3D}");
    }
}
