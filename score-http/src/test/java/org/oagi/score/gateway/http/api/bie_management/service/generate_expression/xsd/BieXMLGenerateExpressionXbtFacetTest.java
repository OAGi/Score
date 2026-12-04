package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.xsd;

import org.jdom2.Element;
import org.jdom2.Namespace;
import org.jdom2.output.XMLOutputter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.bie_management.model.Facet;
import org.oagi.score.gateway.http.api.bie_management.model.expression.GenerateExpressionOption;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.GenerationContext;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtManifestId;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtSummaryRecord;
import org.springframework.test.util.ReflectionTestUtils;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;
import java.io.StringReader;
import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A faceted type of an XBT that has a schema definition restricts that XBT (Issue #793), and
 * length-facet eligibility follows the schema definition rather than the semantic parent XBT (Issue #832).
 */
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

    @Test
    void keepsLengthFacetsOnTokenBasedXbtWithDateTimeParent() throws Exception {
        XbtManifestId dateTimeId = new XbtManifestId(BigInteger.valueOf(4));
        XbtSummaryRecord dateTime = xbt(dateTimeId, null, "date time", "xsd:dateTime", null);
        when(context.getXbt(dateTimeId)).thenReturn(dateTime);

        XbtSummaryRecord dateHour = xbt(new XbtManifestId(BigInteger.valueOf(100)), dateTimeId,
                "date hour", "xbt_DateHourType",
                "<xsd:annotation><xsd:documentation>ISO 8601 date hour</xsd:documentation></xsd:annotation>"
                        + "<xsd:restriction base=\"xsd:token\">"
                        + "<xsd:pattern value=\"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}\"/>"
                        + "</xsd:restriction>");

        Element restriction = facetedRestriction(dateHour, new Facet(BigInteger.valueOf(3), BigInteger.valueOf(40), null));

        assertEquals("xbt_DateHourType", restriction.getAttributeValue("base"));
        assertEquals(List.of("minLength", "maxLength"),
                restriction.getChildren().stream().map(Element::getName).toList());
        assertEquals("3", restriction.getChild("minLength", XSD).getAttributeValue("value"));
        assertEquals("40", restriction.getChild("maxLength", XSD).getAttributeValue("value"));
        assertValidXmlSchema(schema);
    }

    @Test
    void followsChainedXbtRestrictionBaseToAllowLengthFacets() throws Exception {
        XbtManifestId dateTimeId = new XbtManifestId(BigInteger.valueOf(4));
        XbtSummaryRecord dateTime = xbt(dateTimeId, null, "date time", "xsd:dateTime", null);
        when(context.getXbt(dateTimeId)).thenReturn(dateTime);

        XbtManifestId dateHourId = new XbtManifestId(BigInteger.valueOf(101));
        XbtSummaryRecord dateHour = xbt(dateHourId, dateTimeId,
                "date hour", "xbt_DateHourType",
                "<xsd:restriction base=\"xsd:token\"><xsd:pattern value=\"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}\"/></xsd:restriction>");
        when(context.getXbt(dateHourId)).thenReturn(dateHour);
        when(context.findXbtByBuiltInType("xbt_DateHourType")).thenReturn(dateHour);

        // Even if subTypeOfXbtId points to xsd:dateTime, the schema definition restricts xbt_DateHourType -> xsd:token.
        XbtSummaryRecord derived = xbt(new XbtManifestId(BigInteger.valueOf(102)), dateTimeId,
                "derived date hour", "xbt_DerivedDateHourType",
                "<xsd:restriction base=\"xbt_DateHourType\"/>");

        Element restriction = facetedRestriction(derived, new Facet(BigInteger.valueOf(10), BigInteger.valueOf(20), null));

        assertEquals("xbt_DerivedDateHourType", restriction.getAttributeValue("base"));
        assertEquals(List.of("minLength", "maxLength"),
                restriction.getChildren().stream().map(Element::getName).toList());

        // Ensure referenced xbt_DateHourType is also declared when validating standalone schema.
        expression.addXbtSimpleType(dateHour);
        assertValidXmlSchema(schema);
    }

    @Test
    void allowsLengthFacetsOnListXbt() throws Exception {
        XbtManifestId integerId = new XbtManifestId(BigInteger.valueOf(23));
        XbtSummaryRecord integerXbt = xbt(integerId, null, "integer", "xsd:integer", null);
        when(context.getXbt(integerId)).thenReturn(integerXbt);

        XbtSummaryRecord listXbt = xbt(new XbtManifestId(BigInteger.valueOf(103)), integerId,
                "integer list", "xbt_IntegerListType",
                "<xsd:list itemType=\"xsd:integer\"/>");

        Element restriction = facetedRestriction(listXbt, new Facet(BigInteger.valueOf(1), BigInteger.valueOf(5), null));

        assertEquals("xbt_IntegerListType", restriction.getAttributeValue("base"));
        assertEquals(List.of("minLength", "maxLength"),
                restriction.getChildren().stream().map(Element::getName).toList());
        assertValidXmlSchema(schema);
    }

    @Test
    void omitsLengthFacetsOnUnionXbtEvenWhenParentIsToken() throws Exception {
        XbtManifestId tokenId = new XbtManifestId(BigInteger.valueOf(24));
        XbtSummaryRecord tokenXbt = xbt(tokenId, null, "token", "xsd:token", null);
        when(context.getXbt(tokenId)).thenReturn(tokenXbt);

        XbtSummaryRecord unionXbt = xbt(new XbtManifestId(BigInteger.valueOf(104)), tokenId,
                "token or date", "xbt_TokenOrDateType",
                "<xsd:union memberTypes=\"xsd:token xsd:date\"/>");

        Element restriction = facetedRestriction(unionXbt, new Facet(BigInteger.valueOf(3), BigInteger.valueOf(40), "[0-9A-Z-]+"));

        assertEquals("xbt_TokenOrDateType", restriction.getAttributeValue("base"));
        assertEquals(List.of("pattern"),
                restriction.getChildren().stream().map(Element::getName).toList());
        assertValidXmlSchema(schema);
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
        return facetedRestriction(xbt, new Facet(null, BigInteger.valueOf(40), "[0-9T:-]+"));
    }

    private Element facetedRestriction(XbtSummaryRecord xbt, Facet facet) {
        expression.addXbtSimpleType(xbt, facet, "type_1");
        Element type = schema.getChildren().stream()
                .filter(child -> "type_1".equals(child.getAttributeValue("name")))
                .findFirst().orElseThrow();
        return type.getChild("restriction", XSD);
    }

    private static void assertValidXmlSchema(Element schemaElement) throws SAXException {
        String xml = new XMLOutputter().outputString(schemaElement);
        SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
                .newSchema(new StreamSource(new StringReader(xml)));
    }
}
