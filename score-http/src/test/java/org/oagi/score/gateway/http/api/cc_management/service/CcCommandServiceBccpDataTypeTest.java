package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.repository.BccpCommandRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.BccpQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.DtQueryRepository;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.release_management.repository.ReleaseQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The data type of a BCCP cannot be changed to a CDT, a data type without a based one. */
class CcCommandServiceBccpDataTypeTest {

    private static final BccpManifestId BCCP_MANIFEST_ID = new BccpManifestId(BigInteger.TEN);
    private static final DtManifestId DT_MANIFEST_ID = new DtManifestId(BigInteger.TWO);

    private CcCommandService service;
    private BccpCommandRepository bccpCommandRepository;
    private ScoreUser requester;

    @BeforeEach
    void setUp() {
        service = new CcCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        BccpQueryRepository bccpQueryRepository = mock(BccpQueryRepository.class);
        DtQueryRepository dtQueryRepository = mock(DtQueryRepository.class);
        bccpCommandRepository = mock(BccpCommandRepository.class);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);

        UserId userId = new UserId(BigInteger.ONE);
        requester = new ScoreUser(userId, "dev", "Developer", "dev@example.com", true, List.of(ScoreRole.DEVELOPER));

        ReleaseSummaryRecord release = mock(ReleaseSummaryRecord.class);
        when(release.releaseId()).thenReturn(new ReleaseId(BigInteger.ONE));
        when(release.libraryId()).thenReturn(new LibraryId(BigInteger.ONE));
        BccpSummaryRecord bccp = mock(BccpSummaryRecord.class);
        UserSummaryRecord owner = mock(UserSummaryRecord.class);
        when(owner.userId()).thenReturn(userId);
        when(bccp.owner()).thenReturn(owner);
        when(bccp.state()).thenReturn(CcState.WIP);
        when(bccp.release()).thenReturn(release);
        DtSummaryRecord cdt = mock(DtSummaryRecord.class);
        when(cdt.release()).thenReturn(release);

        when(repositoryFactory.releaseQueryRepository(any())).thenReturn(mock(ReleaseQueryRepository.class));
        when(repositoryFactory.bccpQueryRepository(any())).thenReturn(bccpQueryRepository);
        when(repositoryFactory.bccpCommandRepository(any())).thenReturn(bccpCommandRepository);
        when(repositoryFactory.dtQueryRepository(any())).thenReturn(dtQueryRepository);
        when(bccpQueryRepository.getBccpSummary(BCCP_MANIFEST_ID)).thenReturn(bccp);
        when(dtQueryRepository.getDtSummary(DT_MANIFEST_ID)).thenReturn(cdt);
    }

    @Test
    void updateBccpDt_rejectsACdt() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.updateBccpDt(requester, BCCP_MANIFEST_ID, DT_MANIFEST_ID));

        assertTrue(e.getMessage().contains("CDT"), e.getMessage());
        verify(bccpCommandRepository, never()).updateDt(any(), any());
    }
}
