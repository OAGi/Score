package org.oagi.score.gateway.http.common.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class XmlNameSanitizerTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "PurchaseOrder",
            "Order_ID-1.0",
            "_LeadingUnderscore",
            "a",
            "Übersicht",
            "항목1"
    })
    void leavesAlreadyValidNCNamesUnchanged(String name) {
        assertTrue(XmlNameSanitizer.isValidNCName(name));
        assertSame(name, XmlNameSanitizer.sanitizeNCName(name));
    }

    @ParameterizedTest
    @CsvSource({
            "'In/Out', 'InOut'",
            "'Item#1', 'Item1'",
            "'Discount%Rate', 'DiscountRate'",
            "'A/B #1 %', 'AB1'",
            "'ns:local', 'nslocal'",
            "'Tax (VAT) + Fee', 'TaxVATFee'",
            "'1stItem', '_1stItem'",
            "'-Item', '_-Item'",
            "'.Item', '_.Item'",
            "'#1', '_1'",
            "'100%Pure', '_100Pure'",
            "'///###%%%', '_'",
            "'', '_'"
    })
    void sanitizesInvalidNCNames(String input, String expected) {
        String actual = XmlNameSanitizer.sanitizeNCName(input);
        assertEquals(expected, actual);
        assertTrue(XmlNameSanitizer.isValidNCName(actual), "Expected valid NCName: " + actual);
    }

    @Test
    void returnsNullForNullInput() {
        assertNull(XmlNameSanitizer.sanitizeNCName(null));
    }

    @Test
    void usesValidCustomFallbackWhenEmpty() {
        assertEquals("Schema", XmlNameSanitizer.sanitizeNCName("///###%%%", "Schema"));
        assertEquals("_", XmlNameSanitizer.sanitizeNCName("///###%%%", "123Invalid"));
    }
}
