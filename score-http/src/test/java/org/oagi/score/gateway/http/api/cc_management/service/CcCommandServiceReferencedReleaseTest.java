package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseState;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.release_management.repository.ReleaseQueryRepository;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A component may refer to a component of any release that the target release includes, directly or through
 * another dependency, which are the releases the lists the user picks from hold.
 */
class CcCommandServiceReferencedReleaseTest {

    private static final ReleaseSummaryRecord TARGET = release(1, 1);
    private static final ReleaseSummaryRecord DIRECT = release(2, 2);
    private static final ReleaseSummaryRecord INDIRECT = release(3, 3);
    private static final ReleaseSummaryRecord UNRELATED = release(4, 4);
    private static final ReleaseSummaryRecord SAME_LIBRARY_OTHER = release(5, 1);

    private CcCommandService service;

    private static ReleaseSummaryRecord release(long releaseId, long libraryId) {
        return new ReleaseSummaryRecord(new ReleaseId(BigInteger.valueOf(releaseId)),
                new LibraryId(BigInteger.valueOf(libraryId)), "1", ReleaseState.Published);
    }

    @BeforeEach
    void setUp() {
        service = new CcCommandService();
        RepositoryFactory repositories = mock(RepositoryFactory.class);
        ReleaseQueryRepository releaseQuery = mock(ReleaseQueryRepository.class);
        when(repositories.releaseQueryRepository(any())).thenReturn(releaseQuery);
        // The target includes itself, a direct dependency and the release that dependency includes.
        when(releaseQuery.getIncludedReleaseSummaryList(TARGET.releaseId())).thenReturn(Set.of(TARGET, DIRECT, INDIRECT));
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);
    }

    private void assertAllowed(ReleaseSummaryRecord referenced) {
        ReflectionTestUtils.invokeMethod(service, "assertReferencedReleaseAllowed",
                null, TARGET, referenced, "The base DT", "the new DT", "a base DT");
    }

    @Test
    void aDirectDependencyIsAllowed() {
        assertThatCode(() -> assertAllowed(DIRECT)).doesNotThrowAnyException();
    }

    @Test
    void aReleaseIncludedThroughAnotherDependencyIsAllowed() {
        assertThatCode(() -> assertAllowed(INDIRECT)).doesNotThrowAnyException();
    }

    @Test
    void aReleaseThatIsNotIncludedIsRefused() {
        assertThatThrownBy(() -> assertAllowed(UNRELATED)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("directly or through another dependency");
    }

    @Test
    void anotherReleaseOfTheSameLibraryIsStillRefused() {
        assertThatThrownBy(() -> assertAllowed(SAME_LIBRARY_OTHER)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("same release");
    }
}
