package org.oagi.score.gateway.http.api.agency_id_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListSummaryRecord;
import org.oagi.score.gateway.http.api.agency_id_management.repository.AgencyIdListCommandRepository;
import org.oagi.score.gateway.http.api.agency_id_management.repository.AgencyIdListQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentStateChangeEventPublisher;
import org.oagi.score.gateway.http.api.log_management.repository.LogCommandRepository;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** An Agency ID List cannot be deleted while a Code List or an Agency ID List that is not in WIP uses a value of it. */
class AgencyIdListCommandServiceDeleteInUseTest {

    private final AgencyIdListCommandService service = new AgencyIdListCommandService();
    private final AgencyIdListQueryRepository query = mock(AgencyIdListQueryRepository.class);
    private final AgencyIdListCommandRepository command = mock(AgencyIdListCommandRepository.class);
    private final LogCommandRepository logCommand = mock(LogCommandRepository.class);
    private final AgencyIdListManifestId manifestId = new AgencyIdListManifestId(BigInteger.ONE);
    private final ScoreUser owner =
            new ScoreUser(new UserId(BigInteger.ONE), "owner", "Owner", null, false, List.of(ScoreRole.DEVELOPER));

    @BeforeEach
    void setUp() {
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.agencyIdListQueryRepository(any())).thenReturn(query);
        when(repositoryFactory.agencyIdListCommandRepository(any())).thenReturn(command);
        when(repositoryFactory.logCommandRepository(any())).thenReturn(logCommand);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "stateChangeEventPublisher",
                mock(ComponentStateChangeEventPublisher.class));

        AgencyIdListSummaryRecord summary = mock(AgencyIdListSummaryRecord.class);
        when(summary.state()).thenReturn(CcState.WIP);
        when(summary.owner()).thenReturn(
                new UserSummaryRecord(owner.userId(), "owner", "Owner", List.of(ScoreRole.DEVELOPER)));
        when(summary.namespaceId()).thenReturn(new NamespaceId(BigInteger.ONE));
        when(query.getAgencyIdListSummary(manifestId)).thenReturn(summary);
        when(command.updateState(manifestId, CcState.Deleted)).thenReturn(true);
    }

    @Test
    void refusesToDeleteWhileACodeListBeyondWipUsesIt() {
        when(query.getComponentsBeyondWipUsingValuesOf(manifestId)).thenReturn(List.of("Code List 'Currency'"));

        assertThatThrownBy(() -> service.markAsDeleted(owner, manifestId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Code List 'Currency'")
                .hasMessageContaining("not in WIP");
        verify(command, never()).updateState(any(), any());
    }

    @Test
    void namesTheFirstTenAndCountsTheRest() {
        List<String> users = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            users.add("Code List 'L" + i + "'");
        }
        when(query.getComponentsBeyondWipUsingValuesOf(manifestId)).thenReturn(users);

        assertThatThrownBy(() -> service.markAsDeleted(owner, manifestId))
                .hasMessageContaining("Code List 'L10'")
                .hasMessageContaining("and 2 more")
                .hasMessageNotContaining("Code List 'L11'");
    }

    @Test
    void deletesWhenOnlyWipComponentsUseIt() {
        when(query.getComponentsBeyondWipUsingValuesOf(manifestId)).thenReturn(List.of());

        assertThat(service.markAsDeleted(owner, manifestId)).isTrue();
        verify(command).updateState(manifestId, CcState.Deleted);
    }

    @Test
    void doesNotLookForUsersWhenTheListDoesNotMoveToDeleted() {
        service.updateState(owner, manifestId, CcState.Draft);

        verify(query, never()).getComponentsBeyondWipUsingValuesOf(any());
    }
}
