package org.oagi.score.gateway.http.api.code_list_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentStateChangeEventPublisher;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListDetailsRecord;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.api.code_list_management.repository.CodeListCommandRepository;
import org.oagi.score.gateway.http.api.code_list_management.repository.CodeListQueryRepository;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.log_management.repository.LogCommandRepository;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.release_management.repository.ReleaseQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.data.util.Pair;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** A Code List is uplifted only to a release of its own library. */
class CodeListCommandServiceUpliftTest {

    private final CodeListCommandService service = new CodeListCommandService();
    private final CodeListQueryRepository query = mock(CodeListQueryRepository.class);
    private final CodeListCommandRepository command = mock(CodeListCommandRepository.class);
    private final LogCommandRepository logCommand = mock(LogCommandRepository.class);
    private final ReleaseQueryRepository releaseQuery = mock(ReleaseQueryRepository.class);
    private final CodeListManifestId manifestId = new CodeListManifestId(BigInteger.ONE);
    private final ReleaseId targetReleaseId = new ReleaseId(BigInteger.TEN);
    private final LibraryId libraryA = new LibraryId(BigInteger.ONE);
    private final LibraryId libraryB = new LibraryId(BigInteger.TWO);
    private final ScoreUser user =
            new ScoreUser(new UserId(BigInteger.ONE), "user", "User", null, false, List.of(ScoreRole.END_USER));

    @BeforeEach
    void setUp() {
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.codeListQueryRepository(any())).thenReturn(query);
        when(repositoryFactory.codeListCommandRepository(any())).thenReturn(command);
        when(repositoryFactory.logCommandRepository(any())).thenReturn(logCommand);
        when(repositoryFactory.releaseQueryRepository(any())).thenReturn(releaseQuery);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "stateChangeEventPublisher",
                mock(ComponentStateChangeEventPublisher.class));
    }

    private void libraries(LibraryId sourceLibrary, LibraryId targetLibrary) {
        ReleaseSummaryRecord sourceRelease = mock(ReleaseSummaryRecord.class);
        when(sourceRelease.libraryId()).thenReturn(sourceLibrary);
        CodeListDetailsRecord details = mock(CodeListDetailsRecord.class);
        when(details.release()).thenReturn(sourceRelease);
        when(query.getCodeListDetails(manifestId)).thenReturn(details);

        ReleaseSummaryRecord targetRelease = mock(ReleaseSummaryRecord.class);
        when(targetRelease.libraryId()).thenReturn(targetLibrary);
        when(releaseQuery.getReleaseSummary(targetReleaseId)).thenReturn(targetRelease);
    }

    @Test
    void refusesATargetReleaseOfAnotherLibrary() {
        libraries(libraryA, libraryB);

        assertThatThrownBy(() -> service.uplift(user, manifestId, targetReleaseId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("library of the Code List");
        verify(command, never()).uplift(any(), any(), any());
    }

    @Test
    void upliftsToAReleaseOfTheSameLibrary() {
        libraries(libraryA, libraryA);
        CodeListManifestId newManifestId = new CodeListManifestId(BigInteger.valueOf(5));
        when(command.uplift(user, manifestId, targetReleaseId)).thenReturn(Pair.of(newManifestId, List.of()));
        when(query.getCodeListDetails(newManifestId)).thenReturn(mock(CodeListDetailsRecord.class));

        var response = service.uplift(user, manifestId, targetReleaseId);

        assertThat(response.codeListManifestId()).isEqualTo(newManifestId);
        verify(command).uplift(user, manifestId, targetReleaseId);
    }
}
