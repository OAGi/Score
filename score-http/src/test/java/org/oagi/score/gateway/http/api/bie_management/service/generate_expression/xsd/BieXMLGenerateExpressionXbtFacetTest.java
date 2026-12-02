package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.xsd;

import org.jdom2.Element;
import org.jdom2.Namespace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.GenerationContext;
import org.oagi.score.gateway.http.api.bie_management.model.Facet;
import org.oagi.score.gateway.http.api.bie_management.model.expression.GenerateExpressionOption;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtManifestId;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtSummaryRecord;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A faceted type of an XBT that has a schema definition restricts that XBT (Issue #793). */
class BieXMLGenerateExpressionXbtFacetTest {

    private static final Namespace XSD = Namespace.getNamespace("xsd", "http://www.w3.org/2001/XMLSchema");

    private final BieXMLGenerateExpression expression = new BieXMLGenerateExpression();
    private final GenerationContext context = mock(GenerationContext.class);
    private final Element schema = new Element("schema", XSD);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(expression, "generationContext", context);
        ReflectionTestUtils.setField(expression, "option", new GenerateExpressionOption());
        ReflectionTestUtils.setField(expression, "schemaNode", schema);
        ReflectionTestUtils.setField(expression, "rootElementNode", new Element("element", XSD));
    }

    @Test
    void restrictsADateTimeXbtAndLeavesTheLengthFacetsOut() {
        XbtSummaryRecord xbt = derivedXbt(1, "date time", "xbt_DateTimeType", "xsd:dateTime");

        Element restriction = facetedRestriction(xbt);

        assertEquals("xbt_DateTimeType", restriction.getAttributeValue("base"));
        assertEquals(List.of("pattern"), restriction.getChildren().stream().map(Element::getName).toList());
        assertEquals("xbt_DateTimeType", schema.getChildren().get(0).getAttributeValue("name"), "the XBT is declared");
    }

    @Test
    void restrictsABooleanXbt() {
        XbtSummaryRecord xbt = derivedXbt(3, "boolean", "xbt_BooleanType", "xsd:boolean");

        assertEquals("xbt_BooleanType", facetedRestriction(xbt).getAttributeValue("base"));
    }

    @Test
    void keepsTheLengthFacetOfAnXbtDerivedFromAStringType() {
        XbtSummaryRecord xbt = derivedXbt(5, "code", "xbt_CodeType", "xsd:token");

        assertEquals(List.of("maxLength", "pattern"),
                facetedRestriction(xbt).getChildren().stream().map(Element::getName).toList());
    }

    private XbtSummaryRecord derivedXbt(int id, String name, String typeName, String builtInType) {
        XbtManifestId builtInId = new XbtManifestId(BigInteger.valueOf(id + 1));
        XbtSummaryRecord builtIn = xbt(builtInId, null, builtInType, builtInType, null);
        when(context.getXbt(builtInId)).thenReturn(builtIn);
        return xbt(new XbtManifestId(BigInteger.valueOf(id)), builtInId, name, typeName,
                "<xsd:restriction base=\"" + builtInType + "\"/>");
    }

    private static XbtSummaryRecord xbt(XbtManifestId id, XbtManifestId subTypeOf, String name, String builtInType,
                                        String schemaDefinition) {
        return new XbtSummaryRecord(id, null, subTypeOf, null, name, builtInType,
                null, null, null, null, null, schemaDefinition);
    }

    private Element facetedRestriction(XbtSummaryRecord xbt) {
        expression.addXbtSimpleType(xbt, new Facet(null, BigInteger.valueOf(40), "[0-9T:-]+"), "type_1");
        Element type = schema.getChildren().stream()
                .filter(child -> "type_1".equals(child.getAttributeValue("name")))
                .findFirst().orElseThrow();
        return type.getChild("restriction", XSD);
    }
}
