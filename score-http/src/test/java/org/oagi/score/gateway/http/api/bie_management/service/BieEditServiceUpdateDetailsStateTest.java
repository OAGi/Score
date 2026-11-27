package org.oagi.score.gateway.http.api.bie_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.DataAccessForbiddenException;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.controller.payload.TopLevelAsbiepRequest;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bie_edit.BieEditUpdateDetailRequest;
import org.oagi.score.gateway.http.api.bie_management.repository.TopLevelAsbiepCommandRepository;
import org.oagi.score.gateway.http.api.bie_management.repository.TopLevelAsbiepQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** The details of a BIE are saved only while the BIE is in WIP, and only by its owner or an administrator (Issue #753). */
class BieEditServiceUpdateDetailsStateTest {

    private final BieEditService service = new BieEditService();
    private final TopLevelAsbiepQueryRepository query = mock(TopLevelAsbiepQueryRepository.class);
    private final TopLevelAsbiepCommandRepository command = mock(TopLevelAsbiepCommandRepository.class);
    private final TopLevelAsbiepId topLevelAsbiepId = new TopLevelAsbiepId(BigInteger.ONE);
    private final UserId ownerId = new UserId(BigInteger.ONE);
    private final ScoreUser owner = new ScoreUser(ownerId, "owner", "Owner", null, false, List.of(ScoreRole.END_USER));
    private final ScoreUser other =
            new ScoreUser(new UserId(BigInteger.TWO), "other", "Other", null, false, List.of(ScoreRole.END_USER));
    private final ScoreUser admin =
            new ScoreUser(new UserId(BigInteger.TEN), "admin", "Admin", null, false, List.of(ScoreRole.ADMINISTRATOR));

    @BeforeEach
    void setUp() {
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class, RETURNS_DEEP_STUBS);
        when(repositoryFactory.topLevelAsbiepQueryRepository(any())).thenReturn(query);
        when(repositoryFactory.topLevelAsbiepCommandRepository(any())).thenReturn(command);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
    }

    private void existing(BieState state) {
        TopLevelAsbiepSummaryRecord summary = mock(TopLevelAsbiepSummaryRecord.class);
        when(summary.state()).thenReturn(state);
        when(summary.owner()).thenReturn(new UserSummaryRecord(ownerId, "owner", "Owner", List.of(ScoreRole.END_USER)));
        when(query.getTopLevelAsbiepSummary(topLevelAsbiepId)).thenReturn(summary);
    }

    private BieEditUpdateDetailRequest request() {
        BieEditUpdateDetailRequest request = new BieEditUpdateDetailRequest();
        request.setTopLevelAsbiepId(topLevelAsbiepId);
        request.setTopLevelAsbiepDetail(new TopLevelAsbiepRequest());
        return request;
    }

    @Test
    void refusesASaveOfABieThatLeftWip() {
        for (BieState state : List.of(BieState.QA, BieState.Production)) {
            existing(state);

            assertThatThrownBy(() -> service.updateDetails(owner, request()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("no longer in WIP");
        }
        verify(command, never()).updateTopLevelAsbiep(any());
    }

    @Test
    void refusesASaveOfAnotherUsersQaBieByAnAdministrator() {
        existing(BieState.QA);

        assertThatThrownBy(() -> service.updateDetails(admin, request()))
                .isInstanceOf(IllegalArgumentException.class);
        verify(command, never()).updateTopLevelAsbiep(any());
    }

    @Test
    void refusesASaveOfAWipBieByAnotherUser() {
        existing(BieState.WIP);

        assertThatThrownBy(() -> service.updateDetails(other, request()))
                .isInstanceOf(DataAccessForbiddenException.class);
        verify(command, never()).updateTopLevelAsbiep(any());
    }

    @Test
    void savesAWipBieOfTheOwnerAndOfAnAdministrator() {
        existing(BieState.WIP);

        service.updateDetails(owner, request());
        service.updateDetails(admin, request());

        verify(command, times(2)).updateTopLevelAsbiep(any());
    }
}
