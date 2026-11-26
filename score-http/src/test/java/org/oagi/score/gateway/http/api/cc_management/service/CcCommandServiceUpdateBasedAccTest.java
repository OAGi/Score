package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccDetailsRecord;
import org.oagi.score.gateway.http.api.log_management.model.LogAction;
import org.oagi.score.gateway.http.api.log_management.model.LogId;
import org.oagi.score.gateway.http.api.log_management.repository.LogCommandRepository;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.repository.AccCommandRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.AccQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Setting the base ACC must not close a circle in the base chain.
 */
class CcCommandServiceUpdateBasedAccTest {

    private static final AccManifestId A = new AccManifestId(BigInteger.ONE);
    private static final AccManifestId B = new AccManifestId(BigInteger.TWO);
    private static final AccManifestId C = new AccManifestId(BigInteger.TEN);

    private final ScoreUser requester = mock(ScoreUser.class);
    private CcCommandService service;
    private AccQueryRepository accQuery;
    private AccCommandRepository accCommand;
    private LogCommandRepository logCommand;

    @BeforeEach
    void setUp() {
        service = new CcCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        accQuery = mock(AccQueryRepository.class);
        accCommand = mock(AccCommandRepository.class);
        when(repositoryFactory.accQueryRepository(any())).thenReturn(accQuery);
        when(repositoryFactory.accCommandRepository(any())).thenReturn(accCommand);
        logCommand = mock(LogCommandRepository.class);
        when(repositoryFactory.logCommandRepository(any())).thenReturn(logCommand);
        when(requester.userId()).thenReturn(new UserId(BigInteger.ONE));
        when(requester.isAdministrator()).thenReturn(false);
    }

    private AccSummaryRecord acc(AccManifestId id, AccManifestId base) {
        AccSummaryRecord acc = mock(AccSummaryRecord.class);
        when(acc.accManifestId()).thenReturn(id);
        when(acc.basedAccManifestId()).thenReturn(base);
        when(acc.state()).thenReturn(CcState.WIP);
        when(acc.den()).thenReturn("Acc " + id + ". Details");
        when(acc.owner()).thenReturn(new UserSummaryRecord(new UserId(BigInteger.ONE), "o", "Owner", null));
        when(accQuery.getAccSummary(id)).thenReturn(acc);
        return acc;
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void recordsASetOrDeletedBaseInTheHistory(boolean set) {
        ReleaseSummaryRecord release = new ReleaseSummaryRecord(new ReleaseId(BigInteger.ONE), new LibraryId(BigInteger.ONE), "1.0", null);
        when(acc(A, null).release()).thenReturn(release);
        when(acc(B, null).release()).thenReturn(release);
        AccManifestId base = set ? B : null;
        AccDetailsRecord details = mock(AccDetailsRecord.class);
        when(accQuery.getAccDetails(A)).thenReturn(details);
        when(accCommand.updateBasedAccManifestId(A, base)).thenReturn(true);
        LogId logId = new LogId(BigInteger.TEN);
        when(logCommand.create(eq(details), eq(LogAction.Modified), anyString())).thenReturn(logId);

        service.updateBasedAccManifestId(requester, A, base);

        verify(accCommand).updateLogId(A, logId);
    }

    @Test
    void rejectsTheAccItselfAsItsBase() {
        acc(A, null);

        assertThrows(IllegalArgumentException.class, () -> service.updateBasedAccManifestId(requester, A, A));
        verify(accCommand, never()).updateBasedAccManifestId(any(), any());
    }

    @Test
    void rejectsADirectDescendantAsTheBase() {
        acc(A, null);
        acc(B, A);

        assertThrows(IllegalArgumentException.class, () -> service.updateBasedAccManifestId(requester, A, B));
        verify(accCommand, never()).updateBasedAccManifestId(any(), any());
    }

    @Test
    void rejectsAnIndirectDescendantAsTheBase() {
        acc(A, null);
        acc(B, A);
        acc(C, B);

        assertThrows(IllegalArgumentException.class, () -> service.updateBasedAccManifestId(requester, A, C));
        verify(accCommand, never()).updateBasedAccManifestId(any(), any());
    }
}
