package org.oagi.score.gateway.http.common.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class ValidityTextTest {

    private static final java.time.Instant NOON_IN_NEW_YORK = java.time.Instant.parse("2026-12-04T17:00:00Z");

    @Test
    void theTimeAtWhichALinkIsNotValidAnyMoreSaysItsDateItsTimeAndItsTimeZone() {
        java.time.ZoneId newYork = java.time.ZoneId.of("America/New_York");

        // 12:00 PM EST now, so a link that is valid for 10 minutes is valid until 12:10 PM EST
        assertThat(ValidityText.until(NOON_IN_NEW_YORK, Duration.ofMinutes(10), newYork)).isEqualTo("Dec 4, 2026, 12:10 PM EST");
        assertThat(ValidityText.until(NOON_IN_NEW_YORK, Duration.ofDays(3), newYork)).isEqualTo("Dec 7, 2026, 12:00 PM EST");
        assertThat(ValidityText.until(NOON_IN_NEW_YORK, Duration.ofHours(36), newYork)).isEqualTo("Dec 6, 2026, 12:00 AM EST");
    }

    @Test
    void theTimeZoneIsTheOneOfTheServerAndItsNameFollowsTheSeason() {
        java.time.Instant summer = java.time.Instant.parse("2026-07-04T16:00:00Z");

        assertThat(ValidityText.until(summer, Duration.ofMinutes(10), java.time.ZoneId.of("America/New_York")))
                .isEqualTo("Jul 4, 2026, 12:10 PM EDT");
        assertThat(ValidityText.until(NOON_IN_NEW_YORK, Duration.ofMinutes(10), java.time.ZoneId.of("UTC")))
                .isEqualTo("Dec 4, 2026, 5:10 PM UTC");
        assertThat(ValidityText.until(NOON_IN_NEW_YORK, Duration.ofMinutes(10), java.time.ZoneId.of("Asia/Seoul")))
                .isEqualTo("Dec 5, 2026, 2:10 AM KST");
    }

    @Test
    void theTimeGoesOverTheEndOfTheDayAndOfTheYear() {
        java.time.Instant lateOnNewYearsEve = java.time.Instant.parse("2026-12-31T23:55:00Z");

        assertThat(ValidityText.until(lateOnNewYearsEve, Duration.ofMinutes(10), java.time.ZoneId.of("UTC")))
                .isEqualTo("Jan 1, 2027, 12:05 AM UTC");
    }

    @Test
    void theTimeIsInEnglishWhateverTheLanguageOfTheServerIs() {
        java.util.Locale before = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.KOREAN);

            assertThat(ValidityText.until(NOON_IN_NEW_YORK, Duration.ofMinutes(10), java.time.ZoneId.of("America/New_York")))
                    .isEqualTo("Dec 4, 2026, 12:10 PM EST");
        } finally {
            java.util.Locale.setDefault(before);
        }
    }

    @Test
    void aValidityIsToldInTheUnitThatFitsIt() {
        assertThat(ValidityText.describe(Duration.ofMinutes(10))).isEqualTo("10 minutes");
        assertThat(ValidityText.describe(Duration.ofMinutes(1))).isEqualTo("1 minute");
        assertThat(ValidityText.describe(Duration.ofMinutes(90))).isEqualTo("90 minutes");
        assertThat(ValidityText.describe(Duration.ofHours(1))).isEqualTo("1 hour");
        assertThat(ValidityText.describe(Duration.ofHours(24))).isEqualTo("1 day");
        assertThat(ValidityText.describe(Duration.ofDays(2))).isEqualTo("2 days");
        assertThat(ValidityText.describe(Duration.ofSeconds(20))).isEqualTo("1 minute");
    }
}
