package org.oagi.score.gateway.http.api.code_list_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListValueManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListSummaryRecord;
import org.oagi.score.gateway.http.api.code_list_management.repository.CodeListCommandRepository;
import org.oagi.score.gateway.http.api.code_list_management.repository.CodeListQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentStateChangeEventPublisher;
import org.oagi.score.gateway.http.api.log_management.repository.LogCommandRepository;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** A Code List cannot move to Production while the Agency ID List of its Agency ID List Value is not finished. */
class CodeListCommandServiceProductionAgencyIdListTest {

    private final CodeListCommandService service = new CodeListCommandService();
    private final CodeListQueryRepository query = mock(CodeListQueryRepository.class);
    private final CodeListCommandRepository command = mock(CodeListCommandRepository.class);
    private final LogCommandRepository logCommand = mock(LogCommandRepository.class);
    private final CodeListManifestId manifestId = new CodeListManifestId(BigInteger.ONE);
    private final AgencyIdListValueManifestId valueManifestId = new AgencyIdListValueManifestId(BigInteger.TEN);
    private final ScoreUser owner =
            new ScoreUser(new UserId(BigInteger.ONE), "owner", "Owner", null, false, List.of(ScoreRole.DEVELOPER));

    @BeforeEach
    void setUp() {
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.codeListQueryRepository(any())).thenReturn(query);
        when(repositoryFactory.codeListCommandRepository(any())).thenReturn(command);
        when(repositoryFactory.logCommandRepository(any())).thenReturn(logCommand);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "stateChangeEventPublisher",
                mock(ComponentStateChangeEventPublisher.class));
    }

    private void existing(CcState state) {
        CodeListSummaryRecord summary = mock(CodeListSummaryRecord.class);
        when(summary.state()).thenReturn(state);
        when(summary.owner()).thenReturn(
                new UserSummaryRecord(owner.userId(), "owner", "Owner", List.of(ScoreRole.DEVELOPER)));
        when(summary.namespaceId()).thenReturn(new NamespaceId(BigInteger.ONE));
        when(summary.agencyIdListValueManifestId()).thenReturn(valueManifestId);
        when(query.getCodeListSummary(manifestId)).thenReturn(summary);
        when(query.getAssignedBieSummaryList(manifestId)).thenReturn(List.of());
    }

    @Test
    void refusesProductionWhileTheAgencyIdListIsNotFinished() {
        existing(CcState.QA);
        when(query.getUnfinishedAgencyIdListName(valueManifestId)).thenReturn("ISO 4217");

        assertThatThrownBy(() -> service.updateState(owner, manifestId, CcState.Production))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ISO 4217")
                .hasMessageContaining("'Production' or 'Published'");
        verify(command, never()).updateState(any(), any());
    }

    @Test
    void movesToProductionWhenTheAgencyIdListIsFinished() {
        existing(CcState.QA);
        when(query.getUnfinishedAgencyIdListName(valueManifestId)).thenReturn(null);
        when(command.updateState(manifestId, CcState.Production)).thenReturn(true);

        service.updateState(owner, manifestId, CcState.Production);

        verify(command).updateState(manifestId, CcState.Production);
    }

    @Test
    void doesNotLookForTheListWhenTheCodeListGoesBackToWip() {
        existing(CcState.QA);
        when(command.updateState(manifestId, CcState.WIP)).thenReturn(true);

        service.updateState(owner, manifestId, CcState.WIP);

        verify(query, never()).getUnfinishedAgencyIdListName(any());
    }
}
