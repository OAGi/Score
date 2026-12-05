package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.xsd;

import org.jdom2.Element;
import org.jdom2.Namespace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbie_sc.BbieScSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.expression.GenerateExpressionOption;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.GenerationContext;
import org.oagi.score.gateway.http.api.cc_management.model.Cardinality;
import org.oagi.score.gateway.http.api.cc_management.model.ValueConstraint;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScSummaryRecord;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * XML Schema forbids {@code default} on an {@code <xsd:attribute>} with {@code use="required"}.
 */
class BieXMLGenerateExpressionAttributeDefaultTest {

    private static final Namespace XSD = Namespace.getNamespace("xsd", "http://www.w3.org/2001/XMLSchema");

    private final GenerationContext generationContext = mock(GenerationContext.class, RETURNS_DEEP_STUBS);
    private BieXMLGenerateExpression generator;

    @BeforeEach
    void setUp() {
        generator = new BieXMLGenerateExpression();
        generator.afterPropertiesSet();
        ReflectionTestUtils.setField(generator, "generationContext", generationContext);
        ReflectionTestUtils.setField(generator, "option", new GenerateExpressionOption());
        ReflectionTestUtils.setField(generator, "schemaNode", new Element("schema", XSD));
    }

    private BbieSummaryRecord attributeBbie(Cardinality cardinality, ValueConstraint valueConstraint) {
        BbieSummaryRecord bbie = mock(BbieSummaryRecord.class, RETURNS_DEEP_STUBS);
        when(bbie.cardinality()).thenReturn(cardinality);
        when(bbie.valueConstraint()).thenReturn(valueConstraint);
        when(bbie.definition()).thenReturn(null);
        BccSummaryRecord bcc = mock(BccSummaryRecord.class, RETURNS_DEEP_STUBS);
        when(bcc.den()).thenReturn("Parent. Action Code");
        when(generationContext.queryBasedBCC(bbie)).thenReturn(bcc);
        return bbie;
    }

    private BbieScSummaryRecord bbieSc(Cardinality cardinality, ValueConstraint valueConstraint) {
        BbieScSummaryRecord bbieSc = mock(BbieScSummaryRecord.class, RETURNS_DEEP_STUBS);
        when(bbieSc.cardinality()).thenReturn(cardinality);
        when(bbieSc.valueConstraint()).thenReturn(valueConstraint);
        when(bbieSc.definition()).thenReturn(null);
        DtScSummaryRecord dtSc = mock(DtScSummaryRecord.class, RETURNS_DEEP_STUBS);
        when(dtSc.propertyTerm()).thenReturn("Language");
        when(dtSc.representationTerm()).thenReturn("Code");
        when(generationContext.getDtSc(bbieSc.basedDtScManifestId())).thenReturn(dtSc);
        return bbieSc;
    }

    @Test
    void requiredAttributeBbieWithDefaultValueOmitsDefault() {
        BbieSummaryRecord bbie = attributeBbie(new Cardinality(1, 1), new ValueConstraint("Add", null));

        Element attr = generator.handleAttributeBBIE(bbie, new Element("attribute", XSD));

        assertEquals("required", attr.getAttributeValue("use"));
        assertNull(attr.getAttribute("default"));
    }

    @Test
    void optionalAttributeBbieWithDefaultValueKeepsDefault() {
        BbieSummaryRecord bbie = attributeBbie(new Cardinality(0, 1), new ValueConstraint("Add", null));

        Element attr = generator.handleAttributeBBIE(bbie, new Element("attribute", XSD));

        assertEquals("optional", attr.getAttributeValue("use"));
        assertEquals("Add", attr.getAttributeValue("default"));
    }

    @Test
    void requiredAttributeBbieWithFixedValueKeepsFixed() {
        BbieSummaryRecord bbie = attributeBbie(new Cardinality(1, 1), new ValueConstraint(null, "Add"));

        Element attr = generator.handleAttributeBBIE(bbie, new Element("attribute", XSD));

        assertEquals("required", attr.getAttributeValue("use"));
        assertEquals("Add", attr.getAttributeValue("fixed"));
        assertNull(attr.getAttribute("default"));
    }

    @Test
    void requiredBbieScWithDefaultValueOmitsDefault() {
        BbieScSummaryRecord bbieSc = bbieSc(new Cardinality(1, 1), new ValueConstraint("en-US", null));

        Element attr = generator.handleBBIESCvalue(bbieSc, new Element("attribute", XSD));

        assertEquals("required", attr.getAttributeValue("use"));
        assertNull(attr.getAttribute("default"));
    }

    @Test
    void optionalBbieScWithDefaultValueKeepsDefault() {
        BbieScSummaryRecord bbieSc = bbieSc(new Cardinality(0, 1), new ValueConstraint("en-US", null));

        Element attr = generator.handleBBIESCvalue(bbieSc, new Element("attribute", XSD));

        assertEquals("optional", attr.getAttributeValue("use"));
        assertEquals("en-US", attr.getAttributeValue("default"));
    }

    @Test
    void requiredBbieScWithFixedValueKeepsFixed() {
        BbieScSummaryRecord bbieSc = bbieSc(new Cardinality(1, 1), new ValueConstraint(null, "en-US"));

        Element attr = generator.handleBBIESCvalue(bbieSc, new Element("attribute", XSD));

        assertEquals("required", attr.getAttributeValue("use"));
        assertEquals("en-US", attr.getAttributeValue("fixed"));
        assertNull(attr.getAttribute("default"));
    }
}
