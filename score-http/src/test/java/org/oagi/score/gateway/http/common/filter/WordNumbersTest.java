package org.oagi.score.gateway.http.common.filter;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertTrue;

class WordNumbersTest {

    @ParameterizedTest
    @CsvSource({"item, items", "party, parties", "address, addresses", "box, boxes", "status, statuses",
            "case, cases", "id, ids", "day, days", "child, children", "person, people", "person, persons",
            "criterion, criteria", "index, indices", "index, indexes", "analysis, analyses", "axis, axes",
            "basis, bases", "base, bases", "half, halves", "life, lives"})
    void singularAndPluralAreFormsOfEachOther(String singular, String plural) {
        assertTrue(WordNumbers.forms(singular).contains(plural), singular);
        assertTrue(WordNumbers.forms(plural).contains(singular), plural);
    }

    @ParameterizedTest
    @ValueSource(strings = {"status", "analysis", "class", "address", "bus", "gps"})
    void singularWordThatEndsWithSIsNotShortened(String word) {
        assertTrue(WordNumbers.regularSingulars(word).isEmpty(), word);
    }
}
