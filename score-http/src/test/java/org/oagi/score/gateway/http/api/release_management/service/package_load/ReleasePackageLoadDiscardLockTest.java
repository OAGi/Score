package org.oagi.score.gateway.http.api.release_management.service.package_load;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.release_management.model.ReleasePackageLoadJob;
import org.oagi.score.gateway.http.api.release_management.model.ReleasePackageLoadJobId;
import org.oagi.score.gateway.http.api.release_management.model.ReleasePackageLoadState;
import org.oagi.score.gateway.http.api.release_management.repository.ReleasePackageLoadCommandRepository;
import org.oagi.score.gateway.http.api.release_management.repository.ReleasePackageLoadJobRepository;
import org.oagi.score.gateway.http.api.release_management.repository.ReleasePackageLoadQueryRepository;
import org.oagi.score.gateway.http.api.release_management.repository.ReleasePackageLoadRepositories;
import org.oagi.score.gateway.http.api.release_management.service.package_load.format.ReleasePackageFormats;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReleasePackageLoadDiscardLockTest {

    private static final ScoreUser ADMIN = new ScoreUser(
            new UserId(BigInteger.ONE), "admin", "Admin", "admin@example.com", true, List.of(ScoreRole.ADMINISTRATOR));

    private static final ReleasePackageLoadJob JOB = new ReleasePackageLoadJob(
            new ReleasePackageLoadJobId(BigInteger.valueOf(9)),
            ReleasePackageLoadState.SUCCEEDED, "done", "pkg.zip", "10.0",
            null, "oagi_backup_9", "oagi_discarded_9", "node-1", ADMIN.userId(),
            LocalDateTime.now().minusDays(10), LocalDateTime.now().minusDays(10));

    @Test
    void discardRefusesWhenLoadLockIsHeld() {
        ReleasePackageLoadRepositories repositories = mock(ReleasePackageLoadRepositories.class);
        ReleasePackageLoadQueryRepository query = mock(ReleasePackageLoadQueryRepository.class);
        when(repositories.query()).thenReturn(query);
        when(query.currentSchema()).thenReturn("oagi");

        ReleasePackageLoadDiscarder discarder = mock(ReleasePackageLoadDiscarder.class);
        RedissonClient redisson = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(redisson.getLock(ReleasePackageLoadWorker.LOCK_NAME)).thenReturn(lock);
        when(lock.tryLock()).thenReturn(false);

        ReleasePackageLoadCommandService service = new ReleasePackageLoadCommandService(
                repositories, new ReleasePackageLoadProperties(),
                mock(ReleasePackageLoadWorker.class), mock(ReleasePackageLoadExecutor.class),
                mock(ReleasePackageFormats.class), mock(ReleasePackageLoadPreflight.class),
                discarder, redisson);

        assertThrows(ReleasePackageLoadRefusedException.class, () -> service.discard(ADMIN, JOB.id()));
        verify(discarder, never()).discard(any());
        verify(lock, never()).unlock();
    }

    @Test
    void purgeSkipsWhenLoadLockIsHeld() {
        ReleasePackageLoadRepositories repositories = mock(ReleasePackageLoadRepositories.class);
        ReleasePackageLoadDiscarder discarder = mock(ReleasePackageLoadDiscarder.class);
        RedissonClient redisson = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(redisson.getLock(ReleasePackageLoadWorker.LOCK_NAME)).thenReturn(lock);
        when(lock.tryLock()).thenReturn(false);

        ReleasePackageLoadPurger purger = new ReleasePackageLoadPurger(
                repositories, new ReleasePackageLoadProperties(), discarder, redisson);

        assertEquals(0, purger.purgeBefore(LocalDateTime.now()));
        verify(discarder, never()).discard(any());
        verify(lock, never()).unlock();
    }

    @Test
    void discarderDoesNotDropSchemasWhenJobRowWasNotDeleted() {
        ReleasePackageLoadRepositories repositories = mock(ReleasePackageLoadRepositories.class);
        ReleasePackageLoadJobRepository jobs = mock(ReleasePackageLoadJobRepository.class);
        ReleasePackageLoadCommandRepository command = mock(ReleasePackageLoadCommandRepository.class);
        when(repositories.jobs()).thenReturn(jobs);
        when(repositories.command()).thenReturn(command);
        when(jobs.delete(eq(JOB.id()), eq(ReleasePackageLoadDiscarder.DISCARDABLE))).thenReturn(false);
        when(jobs.findBefore(eq(JOB.id()), eq(ReleasePackageLoadState.SUCCEEDED))).thenReturn(List.of());

        ReleasePackageLoadDiscarder discarder = new ReleasePackageLoadDiscarder(repositories);
        assertEquals(0, discarder.discard(JOB));

        verify(command, never()).dropSchema(anyString());
    }
}
