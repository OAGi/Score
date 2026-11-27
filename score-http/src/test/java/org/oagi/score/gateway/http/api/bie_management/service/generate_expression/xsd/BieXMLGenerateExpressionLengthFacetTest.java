package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.xsd;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** XML Schema allows the length facets only on the string, binary and URI types (Issue #751). */
class BieXMLGenerateExpressionLengthFacetTest {

    @ParameterizedTest
    @ValueSource(strings = {"xsd:string", "xsd:normalizedString", "xsd:token", "xsd:language", "xsd:NCName",
            "xsd:anyURI", "xsd:base64Binary", "xsd:hexBinary", "string"})
    void allowsTheLengthFacetsOnStringBinaryAndUriTypes(String builtInType) {
        assertTrue(BieXMLGenerateExpression.supportsLengthFacets(builtInType), builtInType);
    }

    @ParameterizedTest
    @ValueSource(strings = {"xsd:integer", "xsd:int", "xsd:decimal", "xsd:double", "xsd:float", "xsd:boolean",
            "xsd:dateTime", "xsd:date", "xsd:time", "xsd:duration", "xsd:gYear", "xsd:positiveInteger"})
    void refusesTheLengthFacetsOnNumericDateAndTimeTypes(String builtInType) {
        assertFalse(BieXMLGenerateExpression.supportsLengthFacets(builtInType), builtInType);
    }
}
