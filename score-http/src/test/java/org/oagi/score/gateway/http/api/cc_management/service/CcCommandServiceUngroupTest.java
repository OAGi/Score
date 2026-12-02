package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.ascc.AsccCreateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.bcc.BccCreateRequest;
import org.oagi.score.gateway.http.api.cc_management.model.Cardinality;
import org.oagi.score.gateway.http.api.cc_management.model.Definition;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.EntityType;
import org.oagi.score.gateway.http.api.cc_management.model.ValueConstraint;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.repository.AccCommandRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.AccQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.AsccpQueryRepository;
import org.oagi.score.gateway.http.api.graph.model.CoreComponentGraphContext;
import org.oagi.score.gateway.http.api.graph.model.Node;
import org.oagi.score.gateway.http.api.graph.repository.GraphContextRepository;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.*;

/**
 * Ungroup moves the properties of a group into the owner ACC, and each new association keeps the settings of the
 * one it replaces.
 */
class CcCommandServiceUngroupTest {

    private static final AccManifestId OWNER_ID = new AccManifestId(BigInteger.ONE);
    private static final AsccManifestId GROUP_ASCC_ID = new AsccManifestId(BigInteger.TWO);
    private static final AsccManifestId CHILD_ASCC_ID = new AsccManifestId(BigInteger.valueOf(3));
    private static final BccManifestId CHILD_BCC_ID = new BccManifestId(BigInteger.valueOf(4));
    private static final AsccManifestId NEW_ASCC_ID = new AsccManifestId(BigInteger.valueOf(30));
    private static final BccManifestId NEW_BCC_ID = new BccManifestId(BigInteger.valueOf(40));

    private final ScoreUser requester = mock(ScoreUser.class);
    private final AsccSummaryRecord childAscc = mock(AsccSummaryRecord.class);
    private final BccSummaryRecord childBcc = mock(BccSummaryRecord.class);
    private final Cardinality asccCardinality = new Cardinality(1, 2);
    private final Cardinality bccCardinality = new Cardinality(1, 1);
    private final Definition asccDefinition = new Definition("association definition", "source");
    private final Definition bccDefinition = new Definition("field definition", null);
    private final ValueConstraint valueConstraint = new ValueConstraint("x", null);

    private CcCommandService service;
    private AccCommandRepository accCommand;
    private AccQueryRepository accQuery;
    private AsccSummaryRecord groupAscc;

    @BeforeEach
    void setUp() {
        service = spy(new CcCommandService());
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        accQuery = mock(AccQueryRepository.class);
        AsccpQueryRepository asccpQuery = mock(AsccpQueryRepository.class);
        accCommand = mock(AccCommandRepository.class);
        when(repositoryFactory.accQueryRepository(any())).thenReturn(accQuery);
        when(repositoryFactory.asccpQueryRepository(any())).thenReturn(asccpQuery);
        when(repositoryFactory.accCommandRepository(any())).thenReturn(accCommand);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);

        AccSummaryRecord owner = mock(AccSummaryRecord.class);
        AccSummaryRecord group = mock(AccSummaryRecord.class);
        when(group.release()).thenReturn(mock(ReleaseSummaryRecord.class));
        when(accQuery.getAccSummary(OWNER_ID)).thenReturn(owner);
        groupAscc = mock(AsccSummaryRecord.class);
        when(accQuery.getAsccSummary(GROUP_ASCC_ID)).thenReturn(groupAscc);
        when(groupAscc.asccManifestId()).thenReturn(GROUP_ASCC_ID);
        AsccpSummaryRecord groupAsccp = mock(AsccpSummaryRecord.class);
        AccManifestId groupId = new AccManifestId(BigInteger.TEN);
        when(groupAsccp.roleOfAccManifestId()).thenReturn(groupId);
        when(asccpQuery.getAsccpSummary(any())).thenReturn(groupAsccp);
        when(accQuery.getAccSummary(groupId)).thenReturn(group);

        when(accQuery.getAsccSummary(CHILD_ASCC_ID)).thenReturn(childAscc);
        when(accQuery.getBccSummary(CHILD_BCC_ID)).thenReturn(childBcc);
        when(childAscc.cardinality()).thenReturn(asccCardinality);
        when(childAscc.deprecated()).thenReturn(true);
        when(childAscc.definition()).thenReturn(asccDefinition);
        when(childBcc.cardinality()).thenReturn(bccCardinality);
        when(childBcc.deprecated()).thenReturn(true);
        when(childBcc.nillable()).thenReturn(true);
        when(childBcc.valueConstraint()).thenReturn(valueConstraint);
        when(childBcc.definition()).thenReturn(bccDefinition);

        Node asccNode = mock(Node.class);
        when(asccNode.getType()).thenReturn(Node.NodeType.ASCC);
        doReturn(CHILD_ASCC_ID).when(asccNode).getManifestId();
        Node bccNode = mock(Node.class);
        when(bccNode.getType()).thenReturn(Node.NodeType.BCC);
        doReturn(CHILD_BCC_ID).when(bccNode).getManifestId();
        CoreComponentGraphContext graph = mock(CoreComponentGraphContext.class);
        when(graph.findChildren(any(), anyBoolean())).thenReturn(List.of(asccNode, bccNode));
        GraphContextRepository graphContextRepository = mock(GraphContextRepository.class);
        when(graphContextRepository.buildGraphContext(any(), nullable(ReleaseId.class))).thenReturn(graph);
        ReflectionTestUtils.setField(service, "graphContextRepository", graphContextRepository);

        doReturn(NEW_ASCC_ID).when(service).createAscc(any(), any(), any(), any(), anyBoolean());
        doReturn(NEW_BCC_ID).when(service).createBcc(any(), any(), any(), any(), anyBoolean());
        doReturn(true).when(service).discard(any(), any(AsccManifestId.class), anyBoolean(), any(), any());
    }

    private void ungroup() {
        service.ungroup(requester, OWNER_ID, GROUP_ASCC_ID);
    }

    @Test
    void thePropertiesTakeThePlaceOfTheGroup() {
        // A, the group, B: the group is at index 1.
        when(accQuery.getAssociationSummaryList(OWNER_ID))
                .thenReturn(List.of(mock(BccSummaryRecord.class), groupAscc, mock(BccSummaryRecord.class)));

        service.ungroup(requester, OWNER_ID, GROUP_ASCC_ID);

        assertPositions(1, 2);
    }

    @Test
    void thePropertiesTakeIndexZeroWhenTheGroupIsFirst() {
        // the group, A: the group is at index 0.
        when(accQuery.getAssociationSummaryList(OWNER_ID))
                .thenReturn(List.of(groupAscc, mock(BccSummaryRecord.class)));

        service.ungroup(requester, OWNER_ID, GROUP_ASCC_ID);

        assertPositions(0, 1);
    }

    @Test
    void everyPropertyIsAppendedWhenTheGroupIsNotInTheSequence() {
        when(accQuery.getAssociationSummaryList(OWNER_ID)).thenReturn(List.of());

        service.ungroup(requester, OWNER_ID, GROUP_ASCC_ID);

        assertPositions(-1, -1);
    }

    private void assertPositions(int asccPos, int bccPos) {
        ArgumentCaptor<AsccCreateRequest> ascc = ArgumentCaptor.forClass(AsccCreateRequest.class);
        ArgumentCaptor<BccCreateRequest> bcc = ArgumentCaptor.forClass(BccCreateRequest.class);
        verify(service).createAscc(any(), ascc.capture(), any(), any(), anyBoolean());
        verify(service).createBcc(any(), bcc.capture(), any(), any(), anyBoolean());
        assertEquals(asccPos, ascc.getValue().pos());
        assertEquals(bccPos, bcc.getValue().pos());
    }

    @Test
    void theNewAssociationsKeepTheSettingsOfTheGroup() {
        when(childBcc.entityType()).thenReturn(EntityType.Element);

        ungroup();

        verify(accCommand).update(NEW_ASCC_ID, asccCardinality, true, asccDefinition);
        verify(accCommand).update(NEW_BCC_ID, null, bccCardinality, true, true, valueConstraint, bccDefinition);
        verifyNoMoreInteractions(accCommand);
    }

    @Test
    void anAttributeGetsItsEntityTypeBeforeItsCardinality() {
        when(childBcc.entityType()).thenReturn(EntityType.Attribute);

        ungroup();

        InOrder order = inOrder(accCommand);
        order.verify(accCommand).update(NEW_BCC_ID, EntityType.Attribute, null, null, null, null, null);
        order.verify(accCommand).update(NEW_BCC_ID, null, bccCardinality, true, true, valueConstraint, bccDefinition);
    }
}
