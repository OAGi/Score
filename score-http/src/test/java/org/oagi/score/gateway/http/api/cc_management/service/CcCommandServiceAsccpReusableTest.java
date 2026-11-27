package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.asccp.AsccpUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.repository.AccQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.AsccpCommandRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.AsccpQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** An ASCCP that more than one ASCC refers to cannot be set to non-reusable. */
class CcCommandServiceAsccpReusableTest {

    private static final AsccpManifestId ASCCP_MANIFEST_ID = new AsccpManifestId(BigInteger.TEN);

    private CcCommandService service;
    private AccQueryRepository accQueryRepository;
    private AsccpCommandRepository asccpCommandRepository;
    private AsccpSummaryRecord asccp;
    private ScoreUser requester;

    @BeforeEach
    void setUp() {
        service = new CcCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        AsccpQueryRepository asccpQueryRepository = mock(AsccpQueryRepository.class);
        accQueryRepository = mock(AccQueryRepository.class);
        asccpCommandRepository = mock(AsccpCommandRepository.class);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);

        UserId userId = new UserId(BigInteger.ONE);
        requester = new ScoreUser(userId, "dev", "Developer", "dev@example.com", true, List.of(ScoreRole.DEVELOPER));

        asccp = mock(AsccpSummaryRecord.class);
        UserSummaryRecord owner = mock(UserSummaryRecord.class);
        when(owner.userId()).thenReturn(userId);
        when(asccp.owner()).thenReturn(owner);
        when(asccp.state()).thenReturn(CcState.WIP);
        when(asccp.den()).thenReturn("Party. Party");

        when(repositoryFactory.asccpQueryRepository(any())).thenReturn(asccpQueryRepository);
        when(repositoryFactory.asccpCommandRepository(any())).thenReturn(asccpCommandRepository);
        when(repositoryFactory.accQueryRepository(any())).thenReturn(accQueryRepository);
        when(asccpQueryRepository.getAsccpSummary(ASCCP_MANIFEST_ID)).thenReturn(asccp);
    }

    private void references(int count) {
        when(accQueryRepository.getAsccSummaryList(ASCCP_MANIFEST_ID))
                .thenReturn(Collections.nCopies(count, mock(AsccSummaryRecord.class)));
    }

    private void setReusable(boolean reusable) {
        ReflectionTestUtils.invokeMethod(service, "updateAsccp", requester, new AsccpUpdateRequest(
                ASCCP_MANIFEST_ID, null, null, null, reusable, null, null, null));
    }

    private void verifyStored(boolean reusable) {
        verify(asccpCommandRepository).update(eq(ASCCP_MANIFEST_ID), any(), eq(reusable), any(), any(), any(), any());
    }

    @Test
    void severalReferencesKeepTheAsccpReusable() {
        when(asccp.reusable()).thenReturn(true);
        references(3);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> setReusable(false));

        assertTrue(e.getMessage().contains("3 ASCC reference(s)"), e.getMessage());
        verify(asccpCommandRepository, never()).update(any(), any(), any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void atMostOneReferenceAllowsANonReusableAsccp(int count) {
        when(asccp.reusable()).thenReturn(true);
        references(count);

        setReusable(false);

        verifyStored(false);
    }

    /** One that is non-reusable already, whatever refers to it, can still have its other properties updated. */
    @Test
    void anAsccpThatIsNonReusableAlreadyCanBeUpdated() {
        when(asccp.reusable()).thenReturn(false);
        references(3);

        setReusable(false);

        verifyStored(false);
    }
}
