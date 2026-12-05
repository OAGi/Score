package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.acc.AccUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.asccp.AsccpUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.bccp.BccpUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.Definition;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.repository.*;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * The editor leaves the Definition and the Definition Source out of its request when the user empties them, so a request
 * without either must reach the repository as an empty Definition, which clears the columns, and not as "no Definition",
 * which leaves the stored text as it is.
 */
class CcCommandServiceClearDefinitionTest {

    private static final AccManifestId ACC = new AccManifestId(BigInteger.valueOf(1));
    private static final AsccpManifestId ASCCP = new AsccpManifestId(BigInteger.valueOf(2));
    private static final BccpManifestId BCCP = new BccpManifestId(BigInteger.valueOf(3));
    private static final Definition NO_DEFINITION = new Definition(null, null);

    private CcCommandService service;
    private final ScoreUser requester =
            new ScoreUser(new UserId(BigInteger.ONE), "eu", "End User", "eu@example.com", true, List.of(ScoreRole.END_USER));
    private final AccCommandRepository accCommand = mock(AccCommandRepository.class);
    private final AsccpCommandRepository asccpCommand = mock(AsccpCommandRepository.class);
    private final BccpCommandRepository bccpCommand = mock(BccpCommandRepository.class);

    @BeforeEach
    void setUp() {
        service = new CcCommandService();
        RepositoryFactory factory = mock(RepositoryFactory.class);
        ReflectionTestUtils.setField(service, "repositoryFactory", factory);
        UserSummaryRecord owner = mock(UserSummaryRecord.class);
        when(owner.userId()).thenReturn(requester.userId());

        AccQueryRepository accQuery = mock(AccQueryRepository.class);
        AccSummaryRecord acc = mock(AccSummaryRecord.class);
        when(acc.state()).thenReturn(CcState.WIP);
        when(acc.owner()).thenReturn(owner);
        when(accQuery.getAccSummary(ACC)).thenReturn(acc);
        when(factory.accQueryRepository(any())).thenReturn(accQuery);
        when(factory.accCommandRepository(any())).thenReturn(accCommand);

        AsccpQueryRepository asccpQuery = mock(AsccpQueryRepository.class);
        AsccpSummaryRecord asccp = mock(AsccpSummaryRecord.class);
        when(asccp.state()).thenReturn(CcState.WIP);
        when(asccp.owner()).thenReturn(owner);
        when(asccpQuery.getAsccpSummary(ASCCP)).thenReturn(asccp);
        when(factory.asccpQueryRepository(any())).thenReturn(asccpQuery);
        when(factory.asccpCommandRepository(any())).thenReturn(asccpCommand);

        BccpQueryRepository bccpQuery = mock(BccpQueryRepository.class);
        BccpSummaryRecord bccp = mock(BccpSummaryRecord.class);
        when(bccp.state()).thenReturn(CcState.WIP);
        when(bccp.owner()).thenReturn(owner);
        when(bccpQuery.getBccpSummary(BCCP)).thenReturn(bccp);
        when(factory.bccpQueryRepository(any())).thenReturn(bccpQuery);
        when(factory.bccpCommandRepository(any())).thenReturn(bccpCommand);
    }

    @Test
    void anAccWithoutDefinitionAndSourceIsUpdatedWithAnEmptyDefinition() {
        service.updateAcc(requester, new AccUpdateRequest(ACC, null, "Order", null, null, null, null, null, null));

        verify(accCommand).update(eq(ACC), any(), any(), any(), any(), any(), eq(NO_DEFINITION));
    }

    @Test
    void anAccKeepsTheSourceWhenOnlyTheDefinitionIsCleared() {
        service.updateAcc(requester, new AccUpdateRequest(ACC, null, "Order", null, null, "Source", null, null, null));

        verify(accCommand).update(eq(ACC), any(), any(), any(), any(), any(), eq(new Definition(null, "Source")));
    }

    @Test
    void anAsccpWithoutDefinitionAndSourceIsUpdatedWithAnEmptyDefinition() {
        service.updateAsccpList(requester, List.of(new AsccpUpdateRequest(ASCCP, "Order", null, null, null, null, null, null)));

        verify(asccpCommand).update(eq(ASCCP), any(), any(), any(), any(), any(), eq(NO_DEFINITION));
    }

    @Test
    void aBccpWithoutDefinitionAndSourceIsUpdatedWithAnEmptyDefinition() {
        service.updateBccpList(requester, List.of(
                new BccpUpdateRequest(BCCP, null, null, null, null, null, null, null, null)));

        verify(bccpCommand).update(eq(BCCP), any(), any(), any(), any(), any(), eq(NO_DEFINITION));
    }
}
