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
import org.oagi.score.gateway.http.cache.RecordCache;
import org.oagi.score.gateway.http.common.async.AsyncJob;
import org.oagi.score.gateway.http.common.async.AsyncJobRunner;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReleasePackageLoadWorkerRollbackTest {

    private static final ScoreUser ADMIN = new ScoreUser(
            new UserId(BigInteger.ONE), "admin", "Admin", "admin@example.com", true, List.of(ScoreRole.ADMINISTRATOR));

    private static final ReleasePackageLoadJob JOB = new ReleasePackageLoadJob(
            new ReleasePackageLoadJobId(BigInteger.valueOf(7)),
            ReleasePackageLoadState.SUCCEEDED, "done", "pkg.zip", "10.0",
            null, "oagi_backup_7", null, "node-1", ADMIN.userId(),
            LocalDateTime.now(), LocalDateTime.now());

    private static AsyncJobRunner synchronousRunner() {
        AsyncJobRunner runner = mock(AsyncJobRunner.class);
        doAnswer(invocation -> {
            AsyncJob job = invocation.getArgument(0);
            try {
                job.work().run();
            } catch (Throwable t) {
                if (job.onFailure() != null) {
                    job.onFailure().accept(t);
                }
            } finally {
                if (job.always() != null) {
                    job.always().run();
                }
            }
            return null;
        }).when(runner).run(any(AsyncJob.class));
        return runner;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> providerOf(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        when(provider.getIfAvailable(any())).thenReturn(value);
        return provider;
    }

    @Test
    void concurrentRollbackFailingToAcquireLockDoesNotOverwriteJobState() {
        ReleasePackageLoadRepositories repositories = mock(ReleasePackageLoadRepositories.class);
        ReleasePackageLoadReporter reporter = mock(ReleasePackageLoadReporter.class);
        RedissonClient redisson = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(redisson.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock()).thenReturn(false);

        ReleasePackageLoadWorker worker = new ReleasePackageLoadWorker(
                repositories, new ReleasePackageLoadProperties(), reporter,
                mock(ReleasePackageLoadPreflight.class), mock(ReleasePackageLoadCopier.class),
                redisson, providerOf(mock(ReleasePackageLoadWriteFreeze.class)), providerOf(mock(RecordCache.class)),
                synchronousRunner(), mock(ReleasePackageLoadConnectionPoolRefresher.class),
                mock(ReleasePackageLoadLog.class));

        worker.rollback(JOB, ADMIN);

        verify(reporter, never()).moved(any(), any(), eq(ReleasePackageLoadState.FAILED), anyString());
    }

    @Test
    void failureAfterRollbackSwapReportsRolledBackInsteadOfNotUndone() {
        ReleasePackageLoadRepositories repositories = mock(ReleasePackageLoadRepositories.class);
        ReleasePackageLoadCommandRepository command = mock(ReleasePackageLoadCommandRepository.class);
        ReleasePackageLoadQueryRepository query = mock(ReleasePackageLoadQueryRepository.class);
        ReleasePackageLoadJobRepository jobs = mock(ReleasePackageLoadJobRepository.class);
        when(repositories.command()).thenReturn(command);
        when(repositories.query()).thenReturn(query);
        when(repositories.jobs()).thenReturn(jobs);
        when(query.currentSchema()).thenReturn("oagi");

        ReleasePackageLoadReporter reporter = mock(ReleasePackageLoadReporter.class);
        RedissonClient redisson = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(redisson.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock()).thenReturn(true);

        ReleasePackageLoadConnectionPoolRefresher connections = mock(ReleasePackageLoadConnectionPoolRefresher.class);
        doThrow(new RuntimeException("pool refresh failed")).when(connections).refresh();

        ReleasePackageLoadWorker worker = new ReleasePackageLoadWorker(
                repositories, new ReleasePackageLoadProperties(), reporter,
                mock(ReleasePackageLoadPreflight.class), mock(ReleasePackageLoadCopier.class),
                redisson, providerOf(mock(ReleasePackageLoadWriteFreeze.class)), providerOf(mock(RecordCache.class)),
                synchronousRunner(), connections, mock(ReleasePackageLoadLog.class));

        worker.rollback(JOB, ADMIN);

        verify(reporter).moved(eq(JOB.id()), eq(ADMIN), eq(Set.of(ReleasePackageLoadState.SUCCEEDED)),
                eq(ReleasePackageLoadState.ROLLING_BACK), anyString());
        verify(reporter).moved(eq(JOB.id()), eq(ADMIN), eq(ReleasePackageLoadState.ROLLED_BACK),
                contains(ReleasePackageLoadMessages.ROLLED_BACK));
        verify(reporter, never()).moved(any(), any(), eq(ReleasePackageLoadState.FAILED), anyString());
    }
}
