package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.oagi.score.gateway.http.api.log_management.model.LogAction;
import org.oagi.score.gateway.http.api.log_management.repository.LogCommandRepository;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.repository.AccCommandRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.AccQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.AsccpQueryRepository;
import org.oagi.score.gateway.http.api.graph.model.CoreComponentGraphContext;
import org.oagi.score.gateway.http.api.graph.model.Node;
import org.oagi.score.gateway.http.api.graph.repository.GraphContextRepository;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.*;

/**
 * Ungrouping a group that holds a non-reusable ASCCP: the group association is that ASCCP's only reference, so it
 * has to be discarded before the ASCCP is appended to the owner ACC. The real
 * {@code createAscc} runs here, so its reusable check is exercised.
 */
class CcCommandServiceUngroupReusableTest {

    private static final AccManifestId OWNER_ID = new AccManifestId(BigInteger.ONE);
    private static final AsccManifestId GROUP_ASCC_ID = new AsccManifestId(BigInteger.TWO);
    private static final AsccManifestId CHILD_ASCC_ID = new AsccManifestId(BigInteger.valueOf(3));
    private static final AsccpManifestId CHILD_ASCCP_ID = new AsccpManifestId(BigInteger.valueOf(5));

    private final ScoreUser requester = mock(ScoreUser.class);
    private final AsccpSummaryRecord childAsccp = mock(AsccpSummaryRecord.class);

    private CcCommandService service;
    private AccQueryRepository accQuery;
    private AccCommandRepository accCommand;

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
        when(repositoryFactory.logCommandRepository(any())).thenReturn(mock(LogCommandRepository.class));
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);

        ReleaseSummaryRecord release = mock(ReleaseSummaryRecord.class);
        when(release.libraryId()).thenReturn(new LibraryId(BigInteger.ONE));
        when(release.releaseId()).thenReturn(new ReleaseId(BigInteger.ONE));

        AccSummaryRecord owner = mock(AccSummaryRecord.class);
        when(owner.release()).thenReturn(release);
        when(owner.accManifestId()).thenReturn(OWNER_ID);
        when(accQuery.getAccSummary(OWNER_ID)).thenReturn(owner);

        AsccSummaryRecord groupAscc = mock(AsccSummaryRecord.class);
        when(accQuery.getAsccSummary(GROUP_ASCC_ID)).thenReturn(groupAscc);

        AccManifestId groupAccId = new AccManifestId(BigInteger.TEN);
        AsccpManifestId groupAsccpId = new AsccpManifestId(BigInteger.valueOf(9));
        when(groupAscc.toAsccpManifestId()).thenReturn(groupAsccpId);
        AsccpSummaryRecord groupAsccp = mock(AsccpSummaryRecord.class);
        when(groupAsccp.roleOfAccManifestId()).thenReturn(groupAccId);
        when(asccpQuery.getAsccpSummary(groupAsccpId)).thenReturn(groupAsccp);
        AccSummaryRecord group = mock(AccSummaryRecord.class);
        when(group.release()).thenReturn(release);
        when(accQuery.getAccSummary(groupAccId)).thenReturn(group);

        // The group has one child ASCC, and its ASCCP is not reusable: the child ASCC is its only reference.
        AsccSummaryRecord childAscc = mock(AsccSummaryRecord.class);
        when(childAscc.toAsccpManifestId()).thenReturn(CHILD_ASCCP_ID);
        when(accQuery.getAsccSummary(CHILD_ASCC_ID)).thenReturn(childAscc);
        when(childAsccp.release()).thenReturn(release);
        when(childAsccp.reusable()).thenReturn(false);
        when(asccpQuery.getAsccpSummary(CHILD_ASCCP_ID)).thenReturn(childAsccp);
        when(accQuery.getAsccSummaryList(CHILD_ASCCP_ID)).thenReturn(List.of(childAscc));

        Node asccNode = mock(Node.class);
        when(asccNode.getType()).thenReturn(Node.NodeType.ASCC);
        doReturn(CHILD_ASCC_ID).when(asccNode).getManifestId();
        CoreComponentGraphContext graph = mock(CoreComponentGraphContext.class);
        when(graph.findChildren(any(), anyBoolean())).thenReturn(List.of(asccNode));
        GraphContextRepository graphContextRepository = mock(GraphContextRepository.class);
        when(graphContextRepository.buildGraphContext(any(), nullable(ReleaseId.class))).thenReturn(graph);
        ReflectionTestUtils.setField(service, "graphContextRepository", graphContextRepository);

        // Discarding the group association removes the only reference to the non-reusable ASCCP.
        doAnswer(invocation -> {
            when(accQuery.getAsccSummaryList(CHILD_ASCCP_ID)).thenReturn(List.of());
            return true;
        }).when(service).discard(any(), any(AsccManifestId.class), anyBoolean(), any(), any());
    }

    @Test
    void ungroupingANonReusableAsccpDiscardsTheGroupAssociationBeforeAppendingIt() {
        service.ungroup(requester, OWNER_ID, GROUP_ASCC_ID, 0);

        InOrder order = inOrder(service, accCommand);
        order.verify(service).discard(any(), eq(GROUP_ASCC_ID), anyBoolean(), eq(LogAction.Ungrouped), any());
        order.verify(accCommand).createAscc(eq(OWNER_ID), eq(CHILD_ASCCP_ID), any(), any(), eq(true));
    }
}
