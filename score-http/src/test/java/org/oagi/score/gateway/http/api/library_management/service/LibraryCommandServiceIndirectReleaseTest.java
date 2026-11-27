package org.oagi.score.gateway.http.api.library_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.cc_management.repository.CcCommandRepository;
import org.oagi.score.gateway.http.api.library_management.controller.payload.UpdateLibraryReleaseDependenciesRequest;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.library_management.model.LibrarySummaryRecord;
import org.oagi.score.gateway.http.api.library_management.repository.LibraryQueryRepository;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseDepId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseDependencySummaryRecord;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseState;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.release_management.repository.ReleaseCommandRepository;
import org.oagi.score.gateway.http.api.release_management.repository.ReleaseQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Components of the Working release may refer to the releases it includes through another dependency. A change
 * of the dependencies is blocked when it would leave references to a release that is no longer included.
 */
class LibraryCommandServiceIndirectReleaseTest {

    private static final LibraryId LIBRARY = new LibraryId(BigInteger.ONE);
    private static final LibraryId SPEC_LIBRARY = new LibraryId(BigInteger.TWO);
    private static final LibraryId CCTS_LIBRARY = new LibraryId(BigInteger.valueOf(3));

    private static final ReleaseSummaryRecord WORKING = release(1, LIBRARY, "Working", ReleaseState.Draft);
    private static final ReleaseSummaryRecord SPEC = release(2, SPEC_LIBRARY, "10.12", ReleaseState.Published);
    private static final ReleaseSummaryRecord SPEC_NEXT = release(4, SPEC_LIBRARY, "10.13", ReleaseState.Published);
    private static final ReleaseSummaryRecord CCTS = release(3, CCTS_LIBRARY, "3.1", ReleaseState.Published);

    private final ScoreUser requester =
            new ScoreUser(new UserId(BigInteger.ONE), "admin", "Admin", null, false, List.of(ScoreRole.ADMINISTRATOR));
    private final ReleaseCommandRepository releaseCommand = mock(ReleaseCommandRepository.class);
    private final CcCommandRepository ccCommand = mock(CcCommandRepository.class);
    private LibraryCommandService service;

    private static ReleaseSummaryRecord release(long id, LibraryId library, String num, ReleaseState state) {
        return new ReleaseSummaryRecord(new ReleaseId(BigInteger.valueOf(id)), library, num, state);
    }

    @BeforeEach
    void setUp() {
        LibraryQueryRepository libraryQuery = mock(LibraryQueryRepository.class);
        when(libraryQuery.exists(LIBRARY)).thenReturn(true);
        when(libraryQuery.getLibrarySummaryList()).thenReturn(List.of(
                new LibrarySummaryRecord(LIBRARY, "Library", null, false, false),
                new LibrarySummaryRecord(SPEC_LIBRARY, "connectSpec", null, false, false),
                new LibrarySummaryRecord(CCTS_LIBRARY, "CCTS", null, false, false)));

        // The Working release depends on connectSpec 10.12, which depends on CCTS 3.1.
        ReleaseQueryRepository releaseQuery = mock(ReleaseQueryRepository.class);
        when(releaseQuery.getReleaseSummary(LIBRARY, "Working")).thenReturn(WORKING);
        when(releaseQuery.getReleaseDependencySummaryList(WORKING.releaseId())).thenReturn(List.of(
                new ReleaseDependencySummaryRecord(new ReleaseDepId(BigInteger.ONE), SPEC.releaseId(),
                        SPEC_LIBRARY, SPEC.releaseNum(), SPEC.state())));
        when(releaseQuery.getIncludedReleaseSummaryList(WORKING.releaseId())).thenReturn(Set.of(WORKING, SPEC, CCTS));
        when(releaseQuery.getIncludedReleaseSummaryList(SPEC.releaseId())).thenReturn(Set.of(SPEC, CCTS));
        when(releaseQuery.getIncludedReleaseSummaryList(SPEC_NEXT.releaseId())).thenReturn(Set.of(SPEC_NEXT));
        Map<ReleaseId, ReleaseSummaryRecord> all = List.of(WORKING, SPEC, SPEC_NEXT, CCTS).stream()
                .collect(Collectors.toMap(ReleaseSummaryRecord::releaseId, r -> r));
        when(releaseQuery.getReleaseSummaryList(any(Collection.class))).thenAnswer(invocation ->
                ((Collection<ReleaseId>) invocation.getArgument(0)).stream().map(all::get).toList());

        RepositoryFactory repositories = mock(RepositoryFactory.class);
        when(repositories.libraryQueryRepository(any())).thenReturn(libraryQuery);
        when(repositories.releaseQueryRepository(any())).thenReturn(releaseQuery);
        when(repositories.releaseCommandRepository(any())).thenReturn(releaseCommand);
        when(repositories.ccCommandRepository(any())).thenReturn(ccCommand);
        when(ccCommand.getCrossReleaseReferenceCounts(any(), any())).thenReturn(Map.of());
        when(ccCommand.getCrossReleaseReferenceDetails(any(), any())).thenReturn(Map.of());

        service = new LibraryCommandService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);
    }

    private void referencesToCcts(int count) {
        when(ccCommand.getCrossReleaseReferenceCounts(WORKING.releaseId(), CCTS.releaseId()))
                .thenReturn(Map.of("DT based references", count));
    }

    private void update(ReleaseSummaryRecord... dependencies) {
        service.updateReleaseDependencies(requester, LIBRARY, new UpdateLibraryReleaseDependenciesRequest(
                List.of(dependencies).stream().map(ReleaseSummaryRecord::releaseId).toList()));
    }

    @Test
    void removingTheDependencyIsBlockedWhileTheWorkingReleaseReferencesTheReleaseItIncludes() {
        referencesToCcts(2);
        assertThatThrownBy(() -> update()).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CCTS 3.1")
                .hasMessageContaining("DT based references: 2");
        verify(releaseCommand, org.mockito.Mockito.never()).deleteDeps(any(), any());
    }

    @Test
    void changingTheDependencyToAReleaseThatNoLongerIncludesTheReferencedReleaseIsBlocked() {
        referencesToCcts(1);
        assertThatThrownBy(() -> update(SPEC_NEXT)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CCTS 3.1");
    }

    @Test
    void removingTheDependencyIsAllowedWhenNothingReferencesTheReleaseItIncludes() {
        assertThatCode(() -> update()).doesNotThrowAnyException();
        verify(releaseCommand).deleteDeps(eq(WORKING.releaseId()), any());
    }

    @Test
    void keepingTheDependencyIsAllowedWhileTheIncludedReleaseIsReferenced() {
        referencesToCcts(3);
        assertThatCode(() -> update(SPEC)).doesNotThrowAnyException();
    }
}
