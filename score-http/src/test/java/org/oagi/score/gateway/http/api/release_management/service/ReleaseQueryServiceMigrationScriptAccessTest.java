package org.oagi.score.gateway.http.api.release_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseDetailsRecord;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseState;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.release_management.repository.ReleaseQueryRepository;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.configuration.security.AccessControlAspect;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * The migration script has the accounts of the developers in it: only a developer can ask for it, and only for the release that
 * the page offers it for.
 */
class ReleaseQueryServiceMigrationScriptAccessTest {

    private static final ReleaseId RELEASE = new ReleaseId(BigInteger.TEN);
    private static final LibraryId LIBRARY = new LibraryId(BigInteger.ONE);

    private final ReleaseQueryRepository query = mock(ReleaseQueryRepository.class);
    private ReleaseQueryService service;

    private static ScoreUser userOf(ScoreRole... roles) {
        return new ScoreUser(new UserId(BigInteger.ONE), "user", "User", null, false, List.of(roles));
    }

    @BeforeEach
    void setUp() {
        ReleaseQueryService target = new ReleaseQueryService();
        RepositoryFactory repositories = mock(RepositoryFactory.class);
        when(repositories.releaseQueryRepository(any())).thenReturn(query);
        ReflectionTestUtils.setField(target, "repositoryFactory", repositories);
        // What Spring does with the bean: the check of @AccessControl is made on the call of its method.
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAspect(new AccessControlAspect());
        service = factory.getProxy();

        when(query.getReleaseSummary(RELEASE)).thenReturn(new ReleaseSummaryRecord(RELEASE, LIBRARY, "10.0", ReleaseState.Published));
    }

    private static ReleaseSummaryRecord release(long id, String releaseNum, ReleaseState state) {
        return new ReleaseSummaryRecord(new ReleaseId(BigInteger.valueOf(id)), LIBRARY, releaseNum, state);
    }

    private static ReleaseDetailsRecord details(ReleaseSummaryRecord release, ReleaseSummaryRecord prev) {
        return new ReleaseDetailsRecord(release.releaseId(), LIBRARY, null, release.releaseNum(), release.state(), null, null, null,
                null, null, prev, null, false);
    }

    /**
     * The releases of the library, from the first to the last, are chained by their {@code prev} as the application chains them
     * (a release is put in the chain when it is published), and the working one comes after the last.
     */
    private void libraryHas(ReleaseSummaryRecord... chain) {
        ReleaseSummaryRecord prev = null;
        for (ReleaseSummaryRecord release : chain) {
            when(query.getReleaseDetails(release.releaseId())).thenReturn(details(release, prev));
            prev = release;
        }
        when(query.getReleaseDetails(LIBRARY, "Working")).thenReturn(details(release(99, "Working", ReleaseState.Initialized), prev));
    }

    @Test
    void refusesAUserWhoIsNotADeveloper() {
        for (ScoreUser user : List.of(userOf(ScoreRole.END_USER), userOf(ScoreRole.ADMINISTRATOR), userOf())) {
            assertThrows(AccessControlException.class, () -> service.generateMigrationScript(user, RELEASE, false));
        }
        verifyNoInteractions(query);
    }

    @Test
    void refusesAReleaseThatIsNotPublished() {
        when(query.getReleaseSummary(RELEASE)).thenReturn(release(10, "10.0", ReleaseState.Draft));
        libraryHas(release(10, "10.0", ReleaseState.Draft));   // even when it is in the chain

        assertThrows(IllegalArgumentException.class, () -> service.generateMigrationScript(userOf(ScoreRole.DEVELOPER), RELEASE, false));
    }

    @Test
    void letsADeveloperAskForTheLatestPublishedReleaseWhileANewerOneIsNotPublished() {
        // The releases that are not published yet are not in the chain: the working release follows the published one.
        libraryHas(release(9, "9.0", ReleaseState.Published), release(10, "10.0", ReleaseState.Published));

        assertGetsPastTheChecks(RELEASE);
    }

    @Test
    void goesBackThroughTheChainPastAReleaseThatIsNotPublished() {
        libraryHas(release(10, "10.0", ReleaseState.Published), release(11, "11.0", ReleaseState.Draft), release(12, "12.0", ReleaseState.Initialized));

        assertGetsPastTheChecks(RELEASE);
    }

    @Test
    void refusesTheReleaseThatIsNotPublishedWhateverItsPlace() {
        ReleaseId draft = new ReleaseId(BigInteger.valueOf(11));
        when(query.getReleaseSummary(draft)).thenReturn(release(11, "11.0", ReleaseState.Draft));
        libraryHas(release(10, "10.0", ReleaseState.Published));

        assertThrows(IllegalArgumentException.class, () -> service.generateMigrationScript(userOf(ScoreRole.DEVELOPER), draft, false));
    }

    @Test
    void refusesWhenTheLibraryHasNoPublishedRelease() {
        libraryHas();

        assertThrows(IllegalArgumentException.class, () -> service.generateMigrationScript(userOf(ScoreRole.DEVELOPER), RELEASE, false));
    }

    @Test
    void refusesAnOlderPublishedReleaseWhileANewerOneIsPublished() {
        libraryHas(release(10, "10.0", ReleaseState.Published), release(11, "11.0", ReleaseState.Published));

        assertThrows(IllegalArgumentException.class, () -> service.generateMigrationScript(userOf(ScoreRole.DEVELOPER), RELEASE, false));
    }

    @Test
    void letsADeveloperAskForTheLatestPublishedRelease() {
        libraryHas(release(9, "9.0", ReleaseState.Published), release(10, "10.0", ReleaseState.Published));

        assertGetsPastTheChecks(RELEASE);
    }

    /** It gets past the checks and goes on to the generator, which has no database here. */
    private void assertGetsPastTheChecks(ReleaseId releaseId) {
        Throwable thrown = assertThrows(Throwable.class, () -> service.generateMigrationScript(userOf(ScoreRole.DEVELOPER), releaseId, false));
        org.junit.jupiter.api.Assertions.assertFalse(thrown instanceof AccessControlException || thrown instanceof IllegalArgumentException,
                "was refused: " + thrown);
    }
}
