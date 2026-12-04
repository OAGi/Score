package org.oagi.score.gateway.http.api.export.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.oagi.score.gateway.http.api.cc_management.model.Cardinality;
import org.oagi.score.gateway.http.api.cc_management.model.CcDocument;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.acc.OagisComponentType;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.EntityType;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtSummaryRecord;
import org.oagi.score.gateway.http.api.export.ExportContext;
import org.oagi.score.gateway.http.api.export.model.JsonSchemaNamingStrategy;
import org.oagi.score.gateway.http.api.export.model.SchemaModule;
import org.oagi.score.gateway.http.api.export.model.XmlSchemaNamingStrategy;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceSummaryRecord;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtManifestId;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtSummaryRecord;
import org.oagi.score.gateway.http.common.model.Guid;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;
import java.io.File;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StandaloneExportContextBuilderPathTest {

    private final CcDocument ccDocument = mock(CcDocument.class);

    private NamespaceId namespace(long id, String uri, String prefix) {
        NamespaceId namespaceId = new NamespaceId(BigInteger.valueOf(id));
        when(ccDocument.getNamespace(namespaceId))
                .thenReturn(new NamespaceSummaryRecord(namespaceId, uri, prefix, false));
        return namespaceId;
    }

    private AsccpManifestId asccp(long id, String term, NamespaceId namespaceId) {
        AccManifestId accManifestId = new AccManifestId(BigInteger.valueOf(id));
        AccSummaryRecord acc = mock(AccSummaryRecord.class);
        when(acc.accManifestId()).thenReturn(accManifestId);
        when(acc.den()).thenReturn(term + ". Details");
        when(acc.objectClassTerm()).thenReturn(term);
        when(acc.componentType()).thenReturn(OagisComponentType.Semantics);
        when(acc.namespaceId()).thenReturn(namespaceId);
        when(acc.guid()).thenReturn(new Guid(String.format("%032x", id)));
        when(ccDocument.getAcc(accManifestId)).thenReturn(acc);

        AsccpManifestId asccpManifestId = new AsccpManifestId(BigInteger.valueOf(id));
        AsccpSummaryRecord asccp = mock(AsccpSummaryRecord.class);
        when(asccp.den()).thenReturn(term + ". " + term);
        when(asccp.propertyTerm()).thenReturn(term);
        when(asccp.reusable()).thenReturn(true);
        when(asccp.roleOfAccManifestId()).thenReturn(accManifestId);
        when(asccp.namespaceId()).thenReturn(namespaceId);
        when(asccp.guid()).thenReturn(new Guid(String.format("%032x", 100 + id)));
        when(ccDocument.getAsccp(asccpManifestId)).thenReturn(asccp);
        return asccpManifestId;
    }

    @Test
    void givesEveryNamespaceItsOwnFileAndKeepsThePlainNameForTheRoot() {
        // Two namespaces without a prefix; the root one sorts after the other.
        AsccpManifestId root = asccp(1, "Root", namespace(1, "urn:z-root", null));
        AsccpManifestId child = asccp(2, "Child", namespace(2, "urn:a-dependency", ""));

        AsccSummaryRecord ascc = mock(AsccSummaryRecord.class);
        when(ascc.toAsccpManifestId()).thenReturn(child);
        when(ccDocument.getAssociationListByFromAccManifestId(new AccManifestId(BigInteger.ONE)))
                .thenReturn(List.of(ascc));

        ExportContext context = new StandaloneExportContextBuilder(ccDocument, new ConcurrentHashMap<>())
                .build(root);

        Map<String, String> pathByUri = context.getSchemaModules().stream().collect(Collectors.toMap(
                module -> module.getNamespace().getNamespaceUri(), SchemaModule::getPath));
        assertEquals(Map.of("urn:z-root", "Root", "urn:a-dependency", "Root_ns2"), pathByUri);
    }

    @Test
    void leavesOutOfThePathWhatAFileNameCannotHold() {
        AsccpManifestId root = asccp(1, "In/Out \\ : * ? \"q\" <b> | \t\u0001End", namespace(1, "urn:root", null));

        ExportContext context = new StandaloneExportContextBuilder(ccDocument, new ConcurrentHashMap<>())
                .build(root);

        assertEquals(List.of("InOutqbEnd"),
                context.getSchemaModules().stream().map(SchemaModule::getPath).toList());
    }

    @Test
    void stripsUriUnsafePunctuationSuchAsHashAndPercentFromPath() {
        AsccpManifestId root = asccp(1, "Order/Line #1 % [a]{b}^`End", namespace(1, "urn:root", null));

        ExportContext context = new StandaloneExportContextBuilder(ccDocument, new ConcurrentHashMap<>())
                .build(root);

        assertEquals(List.of("OrderLine1abEnd"),
                context.getSchemaModules().stream().map(SchemaModule::getPath).toList());
    }

    @Test
    void fallsBackToSchemaWhenAllCharactersAreStrippedOrOnlyDots() {
        AsccpManifestId punctuationOnly = asccp(1, "///###%%%", namespace(1, "urn:root1", null));
        AsccpManifestId dotsOnly = asccp(2, "..", namespace(2, "urn:root2", null));

        Map<String, Integer> pathCounter = new ConcurrentHashMap<>();
        ExportContext ctx1 = new StandaloneExportContextBuilder(ccDocument, pathCounter).build(punctuationOnly);
        ExportContext ctx2 = new StandaloneExportContextBuilder(ccDocument, pathCounter).build(dotsOnly);

        assertEquals(List.of("Schema"),
                ctx1.getSchemaModules().stream().map(SchemaModule::getPath).toList());
        assertEquals(List.of("Schema_1"),
                ctx2.getSchemaModules().stream().map(SchemaModule::getPath).toList());
    }

    @Test
    void deduplicatesThreeWayPathCollisionsAfterSanitization() {
        Map<String, Integer> pathCounter = new ConcurrentHashMap<>();
        AsccpManifestId first = asccp(1, "In/Out", namespace(1, "urn:r1", null));
        AsccpManifestId second = asccp(2, "In#Out", namespace(2, "urn:r2", null));
        AsccpManifestId third = asccp(3, "In%Out", namespace(3, "urn:r3", null));

        assertEquals(List.of("InOut"),
                new StandaloneExportContextBuilder(ccDocument, pathCounter).build(first)
                        .getSchemaModules().stream().map(SchemaModule::getPath).toList());
        assertEquals(List.of("InOut_1"),
                new StandaloneExportContextBuilder(ccDocument, pathCounter).build(second)
                        .getSchemaModules().stream().map(SchemaModule::getPath).toList());
        assertEquals(List.of("InOut_2"),
                new StandaloneExportContextBuilder(ccDocument, pathCounter).build(third)
                        .getSchemaModules().stream().map(SchemaModule::getPath).toList());
    }

    @Test
    void standaloneXmlExportWithPunctuationCompilesWithSchemaFactory(@TempDir Path tempDir) throws Exception {
        NamespaceId rootNs = namespace(1, "urn:example:root", "rt");
        NamespaceId childNs = namespace(2, "urn:example:child", "ch");

        AsccpManifestId root = asccp(1, "Order/Line #1 %", rootNs);
        AsccpManifestId child = asccp(2, "Tax % / #Rate", childNs);

        AsccSummaryRecord ascc = mock(AsccSummaryRecord.class);
        when(ascc.den()).thenReturn("Order/Line #1 %. Tax % / #Rate");
        when(ascc.toAsccpManifestId()).thenReturn(child);
        when(ascc.guid()).thenReturn(new Guid(String.format("%032x", 500)));
        when(ascc.cardinality()).thenReturn(new Cardinality(0, 1));

        // Add a BCCP with punctuation as well
        DtManifestId cdtId = new DtManifestId(BigInteger.valueOf(10));
        DtSummaryRecord cdt = mock(DtSummaryRecord.class);
        when(cdt.dtManifestId()).thenReturn(cdtId);
        when(cdt.basedDtManifestId()).thenReturn(null);
        when(cdt.den()).thenReturn("Text. Type");
        when(cdt.dataTypeTerm()).thenReturn("Text");
        when(cdt.representationTerm()).thenReturn("Text");
        when(cdt.namespaceId()).thenReturn(rootNs);
        when(cdt.guid()).thenReturn(new Guid(String.format("%032x", 600)));
        when(ccDocument.getDt(cdtId)).thenReturn(cdt);

        DtManifestId bdtId = new DtManifestId(BigInteger.valueOf(11));
        DtSummaryRecord bdt = mock(DtSummaryRecord.class);
        when(bdt.dtManifestId()).thenReturn(bdtId);
        when(bdt.basedDtManifestId()).thenReturn(cdtId);
        when(bdt.den()).thenReturn("Text. Type");
        when(bdt.dataTypeTerm()).thenReturn("Text");
        when(bdt.representationTerm()).thenReturn("Text");
        when(bdt.namespaceId()).thenReturn(rootNs);
        when(bdt.guid()).thenReturn(new Guid(String.format("%032x", 601)));
        when(ccDocument.getDt(bdtId)).thenReturn(bdt);

        XbtManifestId xbtId = new XbtManifestId(BigInteger.valueOf(20));
        XbtSummaryRecord xbt = mock(XbtSummaryRecord.class);
        when(xbt.xbtManifestId()).thenReturn(xbtId);
        when(xbt.builtInType()).thenReturn("xsd:string");
        when(ccDocument.getXbt(xbtId)).thenReturn(xbt);

        DtAwdPriSummaryRecord awdPri = mock(DtAwdPriSummaryRecord.class);
        when(awdPri.xbtManifestId()).thenReturn(xbtId);
        when(awdPri.isDefault()).thenReturn(true);
        when(ccDocument.getDtAwdPriList(bdtId)).thenReturn(List.of(awdPri));
        when(ccDocument.getDtScListByDtManifestId(bdtId)).thenReturn(List.of());

        BccpManifestId bccpId = new BccpManifestId(BigInteger.valueOf(30));
        BccpSummaryRecord bccp = mock(BccpSummaryRecord.class);
        when(bccp.bccpManifestId()).thenReturn(bccpId);
        when(bccp.propertyTerm()).thenReturn("1st / #Note %");
        when(bccp.den()).thenReturn("1st / #Note %. Text");
        when(bccp.dtManifestId()).thenReturn(bdtId);
        when(bccp.namespaceId()).thenReturn(rootNs);
        when(bccp.guid()).thenReturn(new Guid(String.format("%032x", 700)));
        when(ccDocument.getBccp(bccpId)).thenReturn(bccp);

        BccSummaryRecord bcc = mock(BccSummaryRecord.class);
        when(bcc.toBccpManifestId()).thenReturn(bccpId);
        when(bcc.entityType()).thenReturn(EntityType.Element);
        when(bcc.guid()).thenReturn(new Guid(String.format("%032x", 701)));
        when(bcc.cardinality()).thenReturn(new Cardinality(0, 1));

        when(ccDocument.getAssociationListByFromAccManifestId(new AccManifestId(BigInteger.ONE)))
                .thenReturn(List.of(ascc, bcc));
        when(ccDocument.getAssociationListByFromAccManifestId(new AccManifestId(BigInteger.TWO)))
                .thenReturn(List.of());

        ExportContext context = new StandaloneExportContextBuilder(
                ccDocument, new ConcurrentHashMap<>(), new XmlSchemaNamingStrategy()).build(root);

        XMLExportSchemaModuleVisitor visitor = new XMLExportSchemaModuleVisitor(ccDocument, new XmlSchemaNamingStrategy());
        visitor.setBaseDirectory(tempDir.toFile());

        File rootFile = null;
        for (SchemaModule module : context.getSchemaModules()) {
            module.visit(visitor);
            if ("urn:example:root".equals(module.getNamespace().getNamespaceUri())) {
                rootFile = module.getModuleFile();
            }
        }
        assertNotNull(rootFile);
        assertTrue(rootFile.exists());

        String rootXsd = Files.readString(rootFile.toPath());
        assertTrue(rootXsd.contains("name=\"OrderLine1\""), rootXsd);
        assertTrue(rootXsd.contains("name=\"_1stNote\""), rootXsd);
        assertTrue(rootXsd.contains("ref=\"ch:TaxRate\""), rootXsd);
        assertTrue(rootXsd.contains("schemaLocation=\"OrderLine1_ch.xsd\""), rootXsd);
        assertFalse(rootXsd.contains("#"), "XSD should not contain '#' in names or schemaLocation: " + rootXsd);
        assertFalse(rootXsd.contains("%"), "XSD should not contain '%' in names or schemaLocation: " + rootXsd);

        // Compile the generated XSD (which also resolves the xsd:import schemaLocation on disk)
        File finalRootFile = rootFile;
        SchemaFactory schemaFactory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        assertDoesNotThrow(() -> schemaFactory.newSchema(new StreamSource(finalRootFile)));
    }

    @Test
    void standaloneJsonExportFixesRefPathsWhileKeepingJsonPropertyNames(@TempDir Path tempDir) throws Exception {
        NamespaceId rootNs = namespace(1, "urn:example:root", "rt");
        NamespaceId childNs = namespace(2, "urn:example:child", "ch");

        AsccpManifestId root = asccp(1, "Order/Line #1 %", rootNs);
        AsccpManifestId child = asccp(2, "Tax % / #Rate", childNs);

        AsccSummaryRecord ascc = mock(AsccSummaryRecord.class);
        when(ascc.den()).thenReturn("Order/Line #1 %. Tax % / #Rate");
        when(ascc.toAsccpManifestId()).thenReturn(child);
        when(ascc.guid()).thenReturn(new Guid(String.format("%032x", 500)));
        when(ascc.cardinality()).thenReturn(new Cardinality(0, 1));

        when(ccDocument.getAssociationListByFromAccManifestId(new AccManifestId(BigInteger.ONE)))
                .thenReturn(List.of(ascc));
        when(ccDocument.getAssociationListByFromAccManifestId(new AccManifestId(BigInteger.TWO)))
                .thenReturn(List.of());

        ExportContext context = new StandaloneExportContextBuilder(
                ccDocument, new ConcurrentHashMap<>(), new JsonSchemaNamingStrategy()).build(root);

        JSONExportSchemaModuleVisitor visitor = new JSONExportSchemaModuleVisitor(ccDocument, new JsonSchemaNamingStrategy());
        visitor.setBaseDirectory(tempDir.toFile());

        File rootFile = null;
        File childFile = null;
        for (SchemaModule module : context.getSchemaModules()) {
            module.visit(visitor);
            if ("urn:example:root".equals(module.getNamespace().getNamespaceUri())) {
                rootFile = module.getModuleFile();
            } else if ("urn:example:child".equals(module.getNamespace().getNamespaceUri())) {
                childFile = module.getModuleFile();
            }
        }

        assertNotNull(rootFile);
        assertNotNull(childFile);
        assertEquals("OrderLine1_rt.json", rootFile.getName());
        assertEquals("OrderLine1_ch.json", childFile.getName());

        String rootJson = Files.readString(rootFile.toPath());
        assertTrue(rootJson.contains("\"OrderLine1_ch.json#/$defs/"), rootJson);
        assertTrue(rootJson.contains("\"tax%/#rate\""), "JSON property names should remain unchanged: " + rootJson);
    }
}
