package org.oagi.score.gateway.http.api.bie_management.service;

import org.apache.commons.lang3.tuple.Pair;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.jooq.types.ULong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.abie.AbieId;
import org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieId;
import org.oagi.score.gateway.http.api.bie_management.model.asbiep.AsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieId;
import org.oagi.score.gateway.http.api.bie_management.model.bbiep.BbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.event.BieCopyRequestEvent;
import org.oagi.score.gateway.http.api.bie_management.repository.AsbiepCommandRepository;
import org.oagi.score.gateway.http.api.bie_management.repository.BieCommandRepository;
import org.oagi.score.gateway.http.api.bie_management.repository.TopLevelAsbiepCommandRepository;
import org.oagi.score.gateway.http.api.bie_management.repository.TopLevelAsbiepQueryRepository;
import org.oagi.score.gateway.http.api.business_term_management.service.BusinessTermCommandService;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.common.model.NotFoundException;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.oagi.score.gateway.http.common.model.event.AfterCommitEventPublisher;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.ABIE;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.ASBIE;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.ASBIEP;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.BBIE;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.BBIEP;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.BBIE_SC;

/**
 * The copy request is published after the new BIE row is committed, an unknown source is a 404,
 * and a failed copy neither stays half-written nor leaves the Initiating BIE behind.
 */
class BieCopyServiceTest {

    private static final TopLevelAsbiepId SOURCE_ID = new TopLevelAsbiepId(BigInteger.TEN);
    private static final TopLevelAsbiepId COPY_ID = new TopLevelAsbiepId(BigInteger.valueOf(11));
    private static final List<BusinessContextId> BIZ_CTX = List.of(new BusinessContextId(BigInteger.ONE));

    private final UserId userId = new UserId(BigInteger.ONE);
    private final ScoreUser requester = new ScoreUser(userId, "eu", "End User", "eu@example.com", true, List.of(ScoreRole.END_USER));

    private BieCopyService service;
    private RepositoryFactory repositoryFactory;
    private TopLevelAsbiepQueryRepository topLevelQuery;
    private TopLevelAsbiepCommandRepository topLevelCommand;
    private BieCommandRepository bieCommand;
    private RedisTemplate redisTemplate;
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        service = new BieCopyService();
        repositoryFactory = mock(RepositoryFactory.class);
        topLevelQuery = mock(TopLevelAsbiepQueryRepository.class);
        topLevelCommand = mock(TopLevelAsbiepCommandRepository.class);
        bieCommand = mock(BieCommandRepository.class);
        redisTemplate = mock(RedisTemplate.class);
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));

        when(repositoryFactory.topLevelAsbiepQueryRepository(any())).thenReturn(topLevelQuery);
        when(repositoryFactory.topLevelAsbiepCommandRepository(any())).thenReturn(topLevelCommand);
        when(repositoryFactory.bieCommandRepository(any())).thenReturn(bieCommand);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        AfterCommitEventPublisher eventPublisher = new AfterCommitEventPublisher();
        ReflectionTestUtils.setField(eventPublisher, "redisTemplate", redisTemplate);
        ReflectionTestUtils.setField(service, "eventPublisher", eventPublisher);
        ReflectionTestUtils.setField(service, "transactionManager", transactionManager);
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private TopLevelAsbiepSummaryRecord source() {
        TopLevelAsbiepSummaryRecord source = mock(TopLevelAsbiepSummaryRecord.class);
        ReleaseSummaryRecord release = mock(ReleaseSummaryRecord.class);
        when(release.releaseId()).thenReturn(new ReleaseId(BigInteger.ONE));
        when(source.release()).thenReturn(release);
        return source;
    }

    @Test
    void anUnknownSourceBieIsNotFound() {
        when(topLevelQuery.getTopLevelAsbiepSummary(SOURCE_ID)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> service.copyBie(requester, SOURCE_ID, BIZ_CTX));
        verify(redisTemplate, never()).convertAndSend(any(String.class), any(Object.class));
    }

    @Test
    void theCopyRequestIsPublishedOnlyAfterTheCommit() {
        TopLevelAsbiepSummaryRecord source = source();
        when(topLevelQuery.getTopLevelAsbiepSummary(SOURCE_ID)).thenReturn(source);
        when(topLevelCommand.insertTopLevelAsbiep(any())).thenReturn(COPY_ID);
        TransactionSynchronizationManager.initSynchronization();

        service.copyBie(requester, SOURCE_ID, BIZ_CTX);

        verify(redisTemplate, never()).convertAndSend(any(String.class), any(Object.class));
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(redisTemplate).convertAndSend(eq("bieCopyRequestEvent"), any(Object.class));
    }

    @Test
    void aFailedCopyRemovesTheInitiatingBie() {
        SessionService sessionService = mock(SessionService.class);
        when(sessionService.getScoreUserByUserId(userId)).thenReturn(requester);
        RedissonClient redissonClient = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(lock.tryLock()).thenReturn(true);
        when(redissonClient.getLock(any(String.class))).thenReturn(lock);
        ReflectionTestUtils.setField(service, "sessionService", sessionService);
        ReflectionTestUtils.setField(service, "redissonClient", redissonClient);
        // the source cannot be read, so the copy fails half-way
        when(topLevelQuery.getTopLevelAsbiepSummary(SOURCE_ID)).thenThrow(new IllegalStateException("boom"));

        service.onEventReceived(new BieCopyRequestEvent(userId, SOURCE_ID, COPY_ID, BIZ_CTX));

        verify(bieCommand).deleteByTopLevelAsbiepIdList((Collection<TopLevelAsbiepId>) List.of(COPY_ID));
        verify(lock).unlock();
    }

    @Test
    void copyContextCopiesBusinessTermsAfterEuegCleanup() throws Exception {
        ScoreUser developer = new ScoreUser(userId, "dev", "Developer", "dev@example.com", true, List.of(ScoreRole.DEVELOPER));
        SessionService sessionService = mock(SessionService.class);
        when(sessionService.getScoreUserByUserId(userId)).thenReturn(developer);
        ReflectionTestUtils.setField(service, "sessionService", sessionService);

        BieRepository bieRepository = mock(BieRepository.class);
        ReflectionTestUtils.setField(service, "repository", bieRepository);

        AsbiepCommandRepository asbiepCommand = mock(AsbiepCommandRepository.class);
        when(repositoryFactory.asbiepCommandRepository(developer)).thenReturn(asbiepCommand);

        BusinessTermCommandService businessTermCommandService = mock(BusinessTermCommandService.class);
        ReflectionTestUtils.setField(service, "businessTermCommandService", businessTermCommandService);

        TopLevelAsbiepSummaryRecord source = source();
        when(source.topLevelAsbiepId()).thenReturn(SOURCE_ID);
        when(source.asbiepId()).thenReturn(new AsbiepId(BigInteger.valueOf(200)));
        when(topLevelQuery.getTopLevelAsbiepSummary(SOURCE_ID)).thenReturn(source);

        List<String> timeline = new ArrayList<>();
        doAnswer(inv -> {
            timeline.add("copyBusinessTermAssignments");
            return null;
        }).when(businessTermCommandService).copyBusinessTermAssignments(any(), any(), any());

        var create = DSL.using(SQLDialect.MYSQL);
        ReflectionTestUtils.setField(service, "dslContext", DSL.using(new MockConnection(ctx -> {
            String sql = ctx.sql().toLowerCase(Locale.ROOT);
            if (sql.startsWith("select")) {
                if (sql.contains("from `abie`") || sql.contains("from `oagi`.`abie`")) {
                    var result = create.newResult(ABIE.ABIE_ID, ABIE.GUID, ABIE.PATH, ABIE.HASH_PATH,
                            ABIE.BASED_ACC_MANIFEST_ID, ABIE.DEFINITION, ABIE.REMARK, ABIE.BIZ_TERM);
                    var rec = create.newRecord(ABIE.ABIE_ID, ABIE.GUID, ABIE.PATH, ABIE.HASH_PATH,
                            ABIE.BASED_ACC_MANIFEST_ID, ABIE.DEFINITION, ABIE.REMARK, ABIE.BIZ_TERM);
                    rec.set(ABIE.ABIE_ID, ULong.valueOf(100));
                    rec.set(ABIE.BASED_ACC_MANIFEST_ID, ULong.valueOf(1));
                    rec.set(ABIE.PATH, "ASCCP-1>ACC-1");
                    rec.set(ABIE.HASH_PATH, "h1");
                    result.add(rec);
                    return new MockResult[]{new MockResult(1, result)};
                }
                if (sql.contains("from `asbiep`") || sql.contains("from `oagi`.`asbiep`")) {
                    var result = create.newResult(ASBIEP.ASBIEP_ID, ASBIEP.GUID, ASBIEP.PATH, ASBIEP.HASH_PATH,
                            ASBIEP.BASED_ASCCP_MANIFEST_ID, ASBIEP.ROLE_OF_ABIE_ID, ASBIEP.DEFINITION,
                            ASBIEP.REMARK, ASBIEP.BIZ_TERM, ASBIEP.DISPLAY_NAME);
                    var rec = create.newRecord(ASBIEP.ASBIEP_ID, ASBIEP.GUID, ASBIEP.PATH, ASBIEP.HASH_PATH,
                            ASBIEP.BASED_ASCCP_MANIFEST_ID, ASBIEP.ROLE_OF_ABIE_ID, ASBIEP.DEFINITION,
                            ASBIEP.REMARK, ASBIEP.BIZ_TERM, ASBIEP.DISPLAY_NAME);
                    rec.set(ASBIEP.ASBIEP_ID, ULong.valueOf(200));
                    rec.set(ASBIEP.BASED_ASCCP_MANIFEST_ID, ULong.valueOf(2));
                    rec.set(ASBIEP.ROLE_OF_ABIE_ID, ULong.valueOf(100));
                    rec.set(ASBIEP.PATH, "ASCCP-1");
                    rec.set(ASBIEP.HASH_PATH, "h2");
                    result.add(rec);
                    return new MockResult[]{new MockResult(1, result)};
                }
                if (sql.contains("from `bbiep`") || sql.contains("from `oagi`.`bbiep`")) {
                    var result = create.newResult(BBIEP.BBIEP_ID, BBIEP.GUID, BBIEP.PATH, BBIEP.HASH_PATH,
                            BBIEP.BASED_BCCP_MANIFEST_ID, BBIEP.DEFINITION, BBIEP.REMARK,
                            BBIEP.BIZ_TERM, BBIEP.DISPLAY_NAME);
                    var rec = create.newRecord(BBIEP.BBIEP_ID, BBIEP.GUID, BBIEP.PATH, BBIEP.HASH_PATH,
                            BBIEP.BASED_BCCP_MANIFEST_ID, BBIEP.DEFINITION, BBIEP.REMARK,
                            BBIEP.BIZ_TERM, BBIEP.DISPLAY_NAME);
                    rec.set(BBIEP.BBIEP_ID, ULong.valueOf(300));
                    rec.set(BBIEP.BASED_BCCP_MANIFEST_ID, ULong.valueOf(3));
                    rec.set(BBIEP.PATH, "ASCCP-1>ACC-1>BCC-4>BCCP-3");
                    rec.set(BBIEP.HASH_PATH, "h3");
                    result.add(rec);
                    return new MockResult[]{new MockResult(1, result)};
                }
                if ((sql.contains("from `asbie`") || sql.contains("from `oagi`.`asbie`"))
                        && !sql.contains("join")) {
                    var result = create.newResult(ASBIE.ASBIE_ID, ASBIE.GUID, ASBIE.PATH, ASBIE.HASH_PATH,
                            ASBIE.FROM_ABIE_ID, ASBIE.TO_ASBIEP_ID, ASBIE.BASED_ASCC_MANIFEST_ID,
                            ASBIE.DEFINITION, ASBIE.CARDINALITY_MIN, ASBIE.CARDINALITY_MAX,
                            ASBIE.IS_NILLABLE, ASBIE.REMARK, ASBIE.SEQ_KEY, ASBIE.IS_USED, ASBIE.IS_DEPRECATED);
                    var rec = create.newRecord(ASBIE.ASBIE_ID, ASBIE.GUID, ASBIE.PATH, ASBIE.HASH_PATH,
                            ASBIE.FROM_ABIE_ID, ASBIE.TO_ASBIEP_ID, ASBIE.BASED_ASCC_MANIFEST_ID,
                            ASBIE.DEFINITION, ASBIE.CARDINALITY_MIN, ASBIE.CARDINALITY_MAX,
                            ASBIE.IS_NILLABLE, ASBIE.REMARK, ASBIE.SEQ_KEY, ASBIE.IS_USED, ASBIE.IS_DEPRECATED);
                    rec.set(ASBIE.ASBIE_ID, ULong.valueOf(400));
                    rec.set(ASBIE.FROM_ABIE_ID, ULong.valueOf(100));
                    rec.set(ASBIE.TO_ASBIEP_ID, ULong.valueOf(200));
                    rec.set(ASBIE.BASED_ASCC_MANIFEST_ID, ULong.valueOf(5));
                    rec.set(ASBIE.CARDINALITY_MIN, 0);
                    rec.set(ASBIE.CARDINALITY_MAX, 1);
                    rec.set(ASBIE.IS_NILLABLE, (byte) 0);
                    rec.set(ASBIE.IS_USED, (byte) 1);
                    rec.set(ASBIE.IS_DEPRECATED, (byte) 0);
                    rec.set(ASBIE.SEQ_KEY, java.math.BigDecimal.ONE);
                    result.add(rec);
                    return new MockResult[]{new MockResult(1, result)};
                }
                if ((sql.contains("from `bbie`") || sql.contains("from `oagi`.`bbie`"))
                        && !sql.contains("join")) {
                    var result = create.newResult(BBIE.BBIE_ID, BBIE.GUID, BBIE.PATH, BBIE.HASH_PATH,
                            BBIE.BASED_BCC_MANIFEST_ID, BBIE.FROM_ABIE_ID, BBIE.TO_BBIEP_ID,
                            BBIE.XBT_MANIFEST_ID, BBIE.CODE_LIST_MANIFEST_ID, BBIE.AGENCY_ID_LIST_MANIFEST_ID,
                            BBIE.CARDINALITY_MIN, BBIE.CARDINALITY_MAX, BBIE.DEFAULT_VALUE, BBIE.FIXED_VALUE,
                            BBIE.FACET_MIN_LENGTH, BBIE.FACET_MAX_LENGTH, BBIE.FACET_PATTERN,
                            BBIE.IS_NILLABLE, BBIE.IS_NULL, BBIE.DEFINITION, BBIE.EXAMPLE, BBIE.REMARK,
                            BBIE.SEQ_KEY, BBIE.IS_USED, BBIE.IS_DEPRECATED);
                    var rec = create.newRecord(BBIE.BBIE_ID, BBIE.GUID, BBIE.PATH, BBIE.HASH_PATH,
                            BBIE.BASED_BCC_MANIFEST_ID, BBIE.FROM_ABIE_ID, BBIE.TO_BBIEP_ID,
                            BBIE.XBT_MANIFEST_ID, BBIE.CODE_LIST_MANIFEST_ID, BBIE.AGENCY_ID_LIST_MANIFEST_ID,
                            BBIE.CARDINALITY_MIN, BBIE.CARDINALITY_MAX, BBIE.DEFAULT_VALUE, BBIE.FIXED_VALUE,
                            BBIE.FACET_MIN_LENGTH, BBIE.FACET_MAX_LENGTH, BBIE.FACET_PATTERN,
                            BBIE.IS_NILLABLE, BBIE.IS_NULL, BBIE.DEFINITION, BBIE.EXAMPLE, BBIE.REMARK,
                            BBIE.SEQ_KEY, BBIE.IS_USED, BBIE.IS_DEPRECATED);
                    rec.set(BBIE.BBIE_ID, ULong.valueOf(500));
                    rec.set(BBIE.BASED_BCC_MANIFEST_ID, ULong.valueOf(4));
                    rec.set(BBIE.FROM_ABIE_ID, ULong.valueOf(100));
                    rec.set(BBIE.TO_BBIEP_ID, ULong.valueOf(300));
                    rec.set(BBIE.CARDINALITY_MIN, 0);
                    rec.set(BBIE.CARDINALITY_MAX, 1);
                    rec.set(BBIE.IS_NILLABLE, (byte) 0);
                    rec.set(BBIE.IS_NULL, (byte) 0);
                    rec.set(BBIE.IS_USED, (byte) 1);
                    rec.set(BBIE.IS_DEPRECATED, (byte) 0);
                    rec.set(BBIE.SEQ_KEY, java.math.BigDecimal.ONE);
                    result.add(rec);
                    return new MockResult[]{new MockResult(1, result)};
                }
                if (sql.contains("from `bbie_sc`") || sql.contains("from `oagi`.`bbie_sc`")) {
                    return new MockResult[]{new MockResult(0, create.newResult(BBIE_SC.BBIE_SC_ID))};
                }
                if (sql.contains("join `ascc_manifest`") || sql.contains("join `oagi`.`ascc_manifest`")) {
                    return new MockResult[]{new MockResult(0, create.newResult(ASBIE.ASBIE_ID))};
                }
                if (sql.contains("join `bcc_manifest`") || sql.contains("join `oagi`.`bcc_manifest`")) {
                    return new MockResult[]{new MockResult(0, create.newResult(BBIE.BBIE_ID))};
                }
            }
            if (sql.startsWith("insert")) {
                if (sql.contains("into `abie`") || sql.contains("into `oagi`.`abie`")) {
                    var res = create.newResult(ABIE.ABIE_ID);
                    var r = create.newRecord(ABIE.ABIE_ID);
                    r.set(ABIE.ABIE_ID, ULong.valueOf(1100));
                    res.add(r);
                    return new MockResult[]{new MockResult(1, res)};
                }
                if (sql.contains("into `asbiep`") || sql.contains("into `oagi`.`asbiep`")) {
                    var res = create.newResult(ASBIEP.ASBIEP_ID);
                    var r = create.newRecord(ASBIEP.ASBIEP_ID);
                    r.set(ASBIEP.ASBIEP_ID, ULong.valueOf(1200));
                    res.add(r);
                    return new MockResult[]{new MockResult(1, res)};
                }
                if (sql.contains("into `bbiep`") || sql.contains("into `oagi`.`bbiep`")) {
                    var res = create.newResult(BBIEP.BBIEP_ID);
                    var r = create.newRecord(BBIEP.BBIEP_ID);
                    r.set(BBIEP.BBIEP_ID, ULong.valueOf(1300));
                    res.add(r);
                    return new MockResult[]{new MockResult(1, res)};
                }
                if (sql.contains("into `asbie`") || sql.contains("into `oagi`.`asbie`")) {
                    var res = create.newResult(ASBIE.ASBIE_ID);
                    var r = create.newRecord(ASBIE.ASBIE_ID);
                    r.set(ASBIE.ASBIE_ID, ULong.valueOf(1400));
                    res.add(r);
                    return new MockResult[]{new MockResult(1, res)};
                }
                if (sql.contains("into `bbie`") || sql.contains("into `oagi`.`bbie`")) {
                    var res = create.newResult(BBIE.BBIE_ID);
                    var r = create.newRecord(BBIE.BBIE_ID);
                    r.set(BBIE.BBIE_ID, ULong.valueOf(1500));
                    res.add(r);
                    return new MockResult[]{new MockResult(1, res)};
                }
            }
            if (sql.startsWith("delete")) {
                timeline.add(sql);
                return new MockResult[]{new MockResult(1, null)};
            }
            return new MockResult[]{new MockResult(0, null)};
        }), SQLDialect.MYSQL));

        Class<?> type = Class.forName(BieCopyService.class.getName() + "$BieCopyContext");
        var ctor = type.getDeclaredConstructor(BieCopyService.class, ScoreUser.class, BieCopyRequestEvent.class);
        ctor.setAccessible(true);
        Object context = ctor.newInstance(service, developer, new BieCopyRequestEvent(userId, SOURCE_ID, COPY_ID, BIZ_CTX));

        ReflectionTestUtils.invokeMethod(context, "execute");

        verify(businessTermCommandService).copyBusinessTermAssignments(
                eq(developer),
                eq(List.of(Pair.of(new AsbieId(BigInteger.valueOf(400)), new AsbieId(BigInteger.valueOf(1400))))),
                eq(List.of(Pair.of(new BbieId(BigInteger.valueOf(500)), new BbieId(BigInteger.valueOf(1500))))));
        verify(bieRepository).updateState(COPY_ID, BieState.WIP);

        int lastDeleteIdx = -1;
        for (int i = 0; i < timeline.size(); i++) {
            if (timeline.get(i).startsWith("delete")) {
                lastDeleteIdx = i;
            }
        }
        int copyIdx = timeline.indexOf("copyBusinessTermAssignments");
        assertTrue(lastDeleteIdx >= 0, timeline.toString());
        assertTrue(lastDeleteIdx < copyIdx, timeline.toString());
    }
}
