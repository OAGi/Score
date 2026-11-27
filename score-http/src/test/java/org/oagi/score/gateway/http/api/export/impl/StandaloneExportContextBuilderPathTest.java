package org.oagi.score.gateway.http.api.export.impl;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.cc_management.model.CcDocument;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.acc.OagisComponentType;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.export.ExportContext;
import org.oagi.score.gateway.http.api.export.model.SchemaModule;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceSummaryRecord;
import org.oagi.score.gateway.http.common.model.Guid;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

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
}
