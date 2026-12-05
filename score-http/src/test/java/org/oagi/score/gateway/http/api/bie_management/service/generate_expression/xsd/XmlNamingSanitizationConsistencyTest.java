package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.xsd;

import org.jdom2.Element;
import org.jdom2.Namespace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.asbiep.AsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbie_sc.BbieScSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bbiep.BbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.expression.GenerateExpressionOption;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.GenerationContext;
import org.oagi.score.gateway.http.api.cc_management.model.Cardinality;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScId;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScSummaryRecord;
import org.oagi.score.gateway.http.api.export.model.XmlSchemaNamingStrategy;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceSummaryRecord;
import org.oagi.score.gateway.http.common.model.Guid;
import org.oagi.score.gateway.http.common.util.XmlNameSanitizer;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies that Core Component stand-alone XML export ({@link XmlSchemaNamingStrategy})
 * and BIE XML Schema expression ({@link BieXMLGenerateExpression}) apply identical XML NCName
 * sanitization rules for Property Terms containing punctuation.
 */
class XmlNamingSanitizationConsistencyTest {

    private static final Namespace XSD = Namespace.getNamespace("xsd", "http://www.w3.org/2001/XMLSchema");

    private final XmlSchemaNamingStrategy xmlNamingStrategy = new XmlSchemaNamingStrategy();
    private GenerationContext generationContext;
    private Element schemaNode;
    private BieXMLGenerateExpression generator;
    private NamespaceId namespaceId;

    @BeforeEach
    void setUp() {
        generationContext = mock(GenerationContext.class);
        schemaNode = new Element("schema", XSD);
        generator = new BieXMLGenerateExpression();
        generator.afterPropertiesSet();
        ReflectionTestUtils.setField(generator, "generationContext", generationContext);
        ReflectionTestUtils.setField(generator, "option", new GenerateExpressionOption());
        ReflectionTestUtils.setField(generator, "schemaNode", schemaNode);

        namespaceId = new NamespaceId(BigInteger.ONE);
        when(generationContext.findNamespace(namespaceId))
                .thenReturn(new NamespaceSummaryRecord(namespaceId, "urn:example:test", "tst", false));
    }

    @ParameterizedTest
    @CsvSource({
            "'In/Out', 'InOut'",
            "'Item #1', 'Item1'",
            "'Discount % Rate', 'DiscountRate'",
            "'Order/Line #1 %', 'OrderLine1'",
            "'1st / #Note %', '_1stNote'",
            "'Purchase Order', 'PurchaseOrder'"
    })
    void asccpAndAsbiepNamesMatchAcrossStandaloneExportAndBieXml(String propertyTerm, String expectedXmlName) {
        AsccpManifestId asccpId = new AsccpManifestId(BigInteger.TEN);
        AsccpSummaryRecord asccp = mock(AsccpSummaryRecord.class);
        when(asccp.asccpManifestId()).thenReturn(asccpId);
        when(asccp.propertyTerm()).thenReturn(propertyTerm);
        when(asccp.den()).thenReturn(propertyTerm + ". Details");
        when(asccp.namespaceId()).thenReturn(namespaceId);

        // 1. CC stand-alone export naming strategy
        String ccName = xmlNamingStrategy.asccpName(asccp);

        // 2. BIE top-level ASBIEP
        AsbiepSummaryRecord topAsbiep = mock(AsbiepSummaryRecord.class);
        when(topAsbiep.getGuid()).thenReturn(new Guid("00000000000000000000000000000001"));
        when(topAsbiep.basedAsccpManifestId()).thenReturn(asccpId);
        TopLevelAsbiepSummaryRecord topLevelAsbiep = mock(TopLevelAsbiepSummaryRecord.class);
        when(topLevelAsbiep.topLevelAsbiepId()).thenReturn(new TopLevelAsbiepId(BigInteger.ONE));
        when(generationContext.queryBasedASCCP(topAsbiep)).thenReturn(asccp);
        when(generationContext.getAsccp(asccpId)).thenReturn(asccp);

        Element topElement = generator.generateTopLevelASBIEP(topAsbiep, topLevelAsbiep);
        String bieTopName = topElement.getAttributeValue("name");

        // 3. BIE nested ASBIEP
        AsbiepSummaryRecord nestedAsbiep = mock(AsbiepSummaryRecord.class);
        when(nestedAsbiep.basedAsccpManifestId()).thenReturn(asccpId);
        Element nestedElement = new Element("element", XSD);
        generator.generateASBIEP(nestedAsbiep, nestedElement);
        String bieNestedName = nestedElement.getAttributeValue("name");

        assertEquals(expectedXmlName, ccName);
        assertEquals(expectedXmlName, bieTopName);
        assertEquals(expectedXmlName, bieNestedName);
        assertTrue(XmlNameSanitizer.isValidNCName(ccName));
    }

    @ParameterizedTest
    @CsvSource({
            "'In/Out', 'InOut', 'inOut'",
            "'Item #1', 'Item1', 'item1'",
            "'Discount % Rate', 'DiscountRate', 'discountRate'",
            "'1st / #Note %', '_1stNote', '_1stNote'",
            "'#Tag', 'Tag', 'tag'"
    })
    void bccpAndBbieNamesMatchAcrossStandaloneExportAndBieXml(
            String propertyTerm, String expectedElementName, String expectedAttributeName) {
        BccpManifestId bccpId = new BccpManifestId(BigInteger.valueOf(30));
        BccpSummaryRecord bccp = mock(BccpSummaryRecord.class);
        when(bccp.bccpManifestId()).thenReturn(bccpId);
        when(bccp.propertyTerm()).thenReturn(propertyTerm);
        when(bccp.den()).thenReturn(propertyTerm + ". Text");
        when(bccp.namespaceId()).thenReturn(namespaceId);

        String ccElementName = xmlNamingStrategy.bccpName(bccp);
        String ccAttributeName = Character.toLowerCase(ccElementName.charAt(0)) + ccElementName.substring(1);

        AccManifestId fromAccId = new AccManifestId(BigInteger.ONE);
        AccSummaryRecord fromAcc = mock(AccSummaryRecord.class);
        when(fromAcc.namespaceId()).thenReturn(namespaceId);
        when(generationContext.getAcc(fromAccId)).thenReturn(fromAcc);

        BccSummaryRecord bcc = mock(BccSummaryRecord.class);
        when(bcc.den()).thenReturn("Order. " + propertyTerm + ". Text");
        when(bcc.fromAccManifestId()).thenReturn(fromAccId);
        BbieSummaryRecord bbie = mock(BbieSummaryRecord.class);
        when(bbie.cardinality()).thenReturn(new Cardinality(0, 1));
        BbiepSummaryRecord bbiep = mock(BbiepSummaryRecord.class);
        when(bbiep.basedBccpManifestId()).thenReturn(bccpId);
        when(generationContext.queryBasedBCC(bbie)).thenReturn(bcc);
        when(generationContext.findBBIEP(bbie.toBbiepId(), null)).thenReturn(bbiep);
        when(generationContext.getBccp(bccpId)).thenReturn(bccp);

        Element bbieElement = new Element("element", XSD);
        generator.handleElementBBIE(bbie, bbieElement);

        Element bbieAttribute = new Element("attribute", XSD);
        generator.handleAttributeBBIE(bbie, bbieAttribute);

        assertEquals(expectedElementName, ccElementName);
        assertEquals(expectedElementName, bbieElement.getAttributeValue("name"));
        assertEquals(expectedAttributeName, ccAttributeName);
        assertEquals(expectedAttributeName, bbieAttribute.getAttributeValue("name"));
        assertTrue(XmlNameSanitizer.isValidNCName(bbieElement.getAttributeValue("name")));
        assertTrue(XmlNameSanitizer.isValidNCName(bbieAttribute.getAttributeValue("name")));
    }

    @ParameterizedTest
    @CsvSource({
            "'In/Out', 'Code', 'inOutCode'",
            "'Tax %', 'Text', 'tax'",
            "'#1', 'Code', '_1Code'"
    })
    void bbieScAttributeNameIsSanitizedToValidNCName(String propertyTerm, String representationTerm, String expectedPrefixOrName) {
        DtManifestId dtId = new DtManifestId(BigInteger.valueOf(10));
        DtSummaryRecord dt = mock(DtSummaryRecord.class);
        when(dt.dtManifestId()).thenReturn(dtId);
        when(dt.namespaceId()).thenReturn(namespaceId);

        DtScManifestId dtScId = new DtScManifestId(BigInteger.valueOf(20));
        DtScSummaryRecord dtSc = mock(DtScSummaryRecord.class);
        when(dtSc.dtScManifestId()).thenReturn(dtScId);
        when(dtSc.ownerDtManifestId()).thenReturn(dtId);
        when(dtSc.propertyTerm()).thenReturn(propertyTerm);
        when(dtSc.representationTerm()).thenReturn(representationTerm);
        when(dtSc.objectClassTerm()).thenReturn("Code");
        when(dtSc.getId()).thenReturn(new DtScId(BigInteger.valueOf(9)));

        BbieScSummaryRecord bbieSc = mock(BbieScSummaryRecord.class);
        when(bbieSc.basedDtScManifestId()).thenReturn(dtScId);
        when(bbieSc.cardinality()).thenReturn(new Cardinality(0, 1));
        when(generationContext.getDtSc(dtScId)).thenReturn(dtSc);
        when(generationContext.getDt(dtId)).thenReturn(dt);

        Element attrNode = new Element("attribute", XSD);
        generator.handleBBIESCvalue(bbieSc, attrNode);

        String bieScName = attrNode.getAttributeValue("name");
        String ccScName = xmlNamingStrategy.bdtScName(dtSc, dt, null);

        assertTrue(XmlNameSanitizer.isValidNCName(bieScName), "BIE SC name must be valid NCName: " + bieScName);
        assertTrue(XmlNameSanitizer.isValidNCName(ccScName), "CC SC name must be valid NCName: " + ccScName);
        assertEquals(expectedPrefixOrName.toLowerCase(), bieScName.toLowerCase());
    }
}
