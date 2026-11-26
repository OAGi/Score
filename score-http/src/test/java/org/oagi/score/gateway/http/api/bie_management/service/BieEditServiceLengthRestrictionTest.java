package org.oagi.score.gateway.http.api.bie_management.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** How the length facets of an inherited BIE (BBIE and BBIE_SC) are merged with those of another BIE. */
class BieEditServiceLengthRestrictionTest {

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            // inherited min, max, base min, max, expected min, max
            "2, 10, -, -, 2, 10",
            "-, -, 2, 10, 2, 10",
            "-, 10, -, 20, -, 10",
            "-, 20, -, 10, -, 10",
            "3, -, 5, -, 5, -",
            "5, -, 3, -, 5, -",
            "5, -, -, 3, -, 3",
            "1, 4, 6, 9, 6, 9",
            "5, -, -, 5, 5, 5",
            "5, -, -, 3, -, 3",
    })
    void keepsTheMoreRestrictiveLengthsAndTakesTheBaseOnAConflict(
            Integer min, Integer max, Integer baseMin, Integer baseMax, Integer expectedMin, Integer expectedMax) {
        assertEquals(new BieEditService.LengthRestriction<>(expectedMin, expectedMax),
                BieEditService.LengthRestriction.merge(min, max, baseMin, baseMax));
    }
}
