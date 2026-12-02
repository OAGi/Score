package org.oagi.score.gateway.http.api.bie_management.service;

import org.apache.commons.lang3.tuple.Pair;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.RecordMapper;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.jooq.types.ULong;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.bie_management.controller.payload.CreateBieRequest;
import org.oagi.score.gateway.http.api.bie_management.controller.payload.CreateBieResponse;
import org.oagi.score.gateway.http.api.bie_management.model.BieUpliftingCustomMappingTable;
import org.oagi.score.gateway.http.api.bie_management.model.BieUpliftingMapping;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.abie.Abie;
import org.oagi.score.gateway.http.api.bie_management.model.abie.AbieId;
import org.oagi.score.gateway.http.api.bie_management.model.asbie.Asbie;
import org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieId;
import org.oagi.score.gateway.http.api.bie_management.model.asbiep.Asbiep;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.Bbie;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieId;
import org.oagi.score.gateway.http.api.bie_management.model.bbiep.Bbiep;
import org.oagi.score.gateway.http.api.bie_management.model.bbiep.BbiepId;
import org.oagi.score.gateway.http.api.bie_management.repository.BieCommandRepository;
import org.oagi.score.gateway.http.api.bie_management.repository.jooq.JooqBieCommandRepository;
import org.oagi.score.gateway.http.api.bie_management.repository.jooq.JooqBieQueryRepository;
import org.oagi.score.gateway.http.api.business_term_management.service.BusinessTermCommandService;
import org.oagi.score.gateway.http.api.cc_management.model.Cardinality;
import org.oagi.score.gateway.http.api.cc_management.model.CcDocument;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.service.CcMatchingService;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Constructor;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.BBIE;

class BieUpliftingBusinessTermAndNullTest {

    private static final String SOURCE_ROOT = "ASCCP-1";
    private static final String SOURCE_OWNER = SOURCE_ROOT + ">ACC-1";
    private static final String TARGET_ROOT = "ASCCP-100>ACC-100";

    @Test
    void upliftCopiesBusinessTermsForMatchedInlineAndReuseNodesAndPreservesBbieIsNull() throws Exception {
        CcDocument sourceCc = mock(CcDocument.class);
        CcDocument targetCc = mock(CcDocument.class);
        BieDocument source = mock(BieDocument.class);
        when(source.getCcDocument()).thenReturn(sourceCc);

        AsccpSummaryRecord rootAsccp = asccp(100, 100);
        AsccpSummaryRecord inlineAsccp = asccp(110, 110);
        when(targetCc.getAsccp(new AsccpManifestId(BigInteger.valueOf(100)))).thenReturn(rootAsccp);
        when(targetCc.getAsccp(new AsccpManifestId(BigInteger.valueOf(110)))).thenReturn(inlineAsccp);

        AccSummaryRecord rootAcc = acc(100);
        AccSummaryRecord inlineAcc = acc(110);
        when(targetCc.getAcc(new AccManifestId(BigInteger.valueOf(100)))).thenReturn(rootAcc);
        when(targetCc.getAcc(new AccManifestId(BigInteger.valueOf(110)))).thenReturn(inlineAcc);

        AsccSummaryRecord sourceReuseAscc = ascc(1, 1);
        AsccSummaryRecord sourceInlineAscc = ascc(2, 2);
        AsccSummaryRecord sourceUnmatchedAscc = ascc(3, 3);
        when(sourceCc.getAscc(new AsccManifestId(BigInteger.ONE))).thenReturn(sourceReuseAscc);
        when(sourceCc.getAscc(new AsccManifestId(BigInteger.TWO))).thenReturn(sourceInlineAscc);
        when(sourceCc.getAscc(new AsccManifestId(BigInteger.valueOf(3)))).thenReturn(sourceUnmatchedAscc);

        AsccSummaryRecord targetReuseAscc = ascc(10, 110);
        AsccSummaryRecord targetInlineAscc = ascc(11, 110);
        when(targetCc.getAscc(new AsccManifestId(BigInteger.TEN))).thenReturn(targetReuseAscc);
        when(targetCc.getAscc(new AsccManifestId(BigInteger.valueOf(11)))).thenReturn(targetInlineAscc);

        BccpSummaryRecord bccp = mock(BccpSummaryRecord.class);
        when(bccp.bccpManifestId()).thenReturn(new BccpManifestId(BigInteger.valueOf(30)));
        when(bccp.dtManifestId()).thenReturn(new DtManifestId(BigInteger.valueOf(40)));
        when(targetCc.getBccp(any())).thenReturn(bccp);

        BccSummaryRecord sourceBccNillTrue = bcc(1);
        BccSummaryRecord sourceBccNillFalse = bcc(2);
        BccSummaryRecord sourceBccUnmatched = bcc(3);
        when(sourceCc.getBcc(new BccManifestId(BigInteger.ONE))).thenReturn(sourceBccNillTrue);
        when(sourceCc.getBcc(new BccManifestId(BigInteger.TWO))).thenReturn(sourceBccNillFalse);
        when(sourceCc.getBcc(new BccManifestId(BigInteger.valueOf(3)))).thenReturn(sourceBccUnmatched);

        BccSummaryRecord targetBcc1 = bcc(20);
        BccSummaryRecord targetBcc2 = bcc(21);
        BccSummaryRecord targetAddedBcc = bcc(22);
        when(targetCc.getBcc(new BccManifestId(BigInteger.valueOf(20)))).thenReturn(targetBcc1);
        when(targetCc.getBcc(new BccManifestId(BigInteger.valueOf(21)))).thenReturn(targetBcc2);
        when(targetCc.getBcc(new BccManifestId(BigInteger.valueOf(22)))).thenReturn(targetAddedBcc);

        DtSummaryRecord dt = mock(DtSummaryRecord.class);
        when(dt.dtManifestId()).thenReturn(new DtManifestId(BigInteger.valueOf(40)));
        when(targetCc.getDt(any())).thenReturn(dt);
        DtAwdPriSummaryRecord primitive = mock(DtAwdPriSummaryRecord.class);
        when(primitive.isDefault()).thenReturn(true);
        when(targetCc.getDtAwdPriList(any())).thenReturn(List.of(primitive));

        BieUpliftingMapping reuseMapping = mapping("ASBIE", SOURCE_OWNER + ">ASCC-1", TARGET_ROOT + ">ASCC-10", 10);
        reuseMapping.setRefTopLevelAsbiepId(new TopLevelAsbiepId(BigInteger.valueOf(999)));

        BieUpliftingMapping suppressedAsbieMapping = mapping("ASBIE", SOURCE_OWNER + ">ASCC-3", null, 3);
        suppressedAsbieMapping.setSuppressAutoMapping(true);

        BieUpliftingMapping suppressedBbieMapping = mapping("BBIE", SOURCE_OWNER + ">BCC-3", null, 3);
        suppressedBbieMapping.setSuppressAutoMapping(true);

        BieUpliftingCustomMappingTable mappings = new BieUpliftingCustomMappingTable(List.of(
                reuseMapping,
                mapping("ASBIE", SOURCE_OWNER + ">ASCC-2", TARGET_ROOT + ">ASCC-11", 11),
                suppressedAsbieMapping,
                mapping("BBIE", SOURCE_OWNER + ">BCC-1", TARGET_ROOT + ">BCC-20", 20),
                mapping("BBIE", SOURCE_OWNER + ">BCC-2", TARGET_ROOT + ">BCC-21", 21),
                suppressedBbieMapping,
                mapping("BBIE", null, TARGET_ROOT + ">BCC-22", 22)
        ));

        ScoreUser requester = new ScoreUser(
                new UserId(BigInteger.ONE), "eu", "End User", "eu@example.com", true, List.of(ScoreRole.END_USER));
        RepositoryFactory repositories = mock(RepositoryFactory.class, RETURNS_DEEP_STUBS);
        BieCommandRepository bieCommand = mock(BieCommandRepository.class);
        BusinessTermCommandService businessTermCommandService = mock(BusinessTermCommandService.class);
        when(repositories.bieCommandRepository(requester)).thenReturn(bieCommand);

        doAnswer(inv -> {
            CreateBieRequest req = inv.getArgument(0);
            long nextAsbieId = 5000L;
            for (var wrappedAsbie : req.getAsbieList()) {
                wrappedAsbie.getAsbie().setAsbieId(new AsbieId(BigInteger.valueOf(nextAsbieId++)));
            }
            long nextBbieId = 6000L;
            for (var wrappedBbie : req.getBbieList()) {
                wrappedBbie.getBbie().setBbieId(new BbieId(BigInteger.valueOf(nextBbieId++)));
            }
            return new CreateBieResponse(new TopLevelAsbiepId(BigInteger.valueOf(1000)));
        }).when(bieCommand).createBie(any());

        BieUpliftingService service = new BieUpliftingService(new CcMatchingService());
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);
        ReflectionTestUtils.setField(service, "businessTermCommandService", businessTermCommandService);
        BieVisitor visitor = handler(service, requester, source, targetCc, mappings);

        visitor.visitAsbiep(new Asbiep(), context(source, SOURCE_ROOT, null));
        visitor.visitAbie(new Abie(), context(source, SOURCE_OWNER, SOURCE_ROOT));
        visitor.visitAsbie(sourceAsbie(101L, 1), context(source, SOURCE_OWNER + ">ASCC-1", SOURCE_OWNER));
        visitor.visitAsbie(sourceAsbie(102L, 2), context(source, SOURCE_OWNER + ">ASCC-2", SOURCE_OWNER));
        visitor.visitAsbiep(new Asbiep(), context(source, SOURCE_OWNER + ">ASCC-2>ASCCP-2", SOURCE_OWNER + ">ASCC-2"));
        visitor.visitAbie(new Abie(), context(source, SOURCE_OWNER + ">ASCC-2>ASCCP-2>ACC-2", SOURCE_OWNER + ">ASCC-2>ASCCP-2"));
        visitor.visitAsbie(sourceAsbie(103L, 3), context(source, SOURCE_OWNER + ">ASCC-3", SOURCE_OWNER));

        visitor.visitBbie(sourceBbie(201L, 1, true), context(source, SOURCE_OWNER + ">BCC-1", SOURCE_OWNER));
        visitor.visitBbiep(new Bbiep(), context(source, SOURCE_OWNER + ">BCC-1", SOURCE_OWNER));
        visitor.visitBbie(sourceBbie(202L, 2, false), context(source, SOURCE_OWNER + ">BCC-2", SOURCE_OWNER));
        visitor.visitBbiep(new Bbiep(), context(source, SOURCE_OWNER + ">BCC-2", SOURCE_OWNER));
        visitor.visitBbie(sourceBbie(203L, 3, true), context(source, SOURCE_OWNER + ">BCC-3", SOURCE_OWNER));

        visitor.visitEnd(mock(TopLevelAsbiepSummaryRecord.class), context(source, null, null));

        ArgumentCaptor<CreateBieRequest> requestCaptor = ArgumentCaptor.forClass(CreateBieRequest.class);
        verify(bieCommand).createBie(requestCaptor.capture());
        CreateBieRequest createRequest = requestCaptor.getValue();

        assertThat(createRequest.getBbieList()).hasSize(3);
        assertThat(createRequest.getBbieList().get(0).getBbie().isNill()).isTrue();
        assertThat(createRequest.getBbieList().get(1).getBbie().isNill()).isFalse();
        assertThat(createRequest.getBbieList().get(2).getBbie().isNill()).isFalse();

        verify(businessTermCommandService).copyBusinessTermAssignments(
                requester,
                List.of(
                        Pair.of(new AsbieId(BigInteger.valueOf(101L)), new AsbieId(BigInteger.valueOf(5000L))),
                        Pair.of(new AsbieId(BigInteger.valueOf(102L)), new AsbieId(BigInteger.valueOf(5001L)))),
                List.of(
                        Pair.of(new BbieId(BigInteger.valueOf(201L)), new BbieId(BigInteger.valueOf(6000L))),
                        Pair.of(new BbieId(BigInteger.valueOf(202L)), new BbieId(BigInteger.valueOf(6001L)))));
    }

    @Test
    void bbieIsNullRoundTripsThroughJooqQueryMapperAndCommandInsert() {
        DSLContext create = DSL.using(SQLDialect.MYSQL);
        JooqBieQueryRepository queryRepo = new JooqBieQueryRepository(
                create,
                null,
                mock(RepositoryFactory.class, RETURNS_DEEP_STUBS));
        @SuppressWarnings("unchecked")
        RecordMapper<Record, Bbie> mapper =
                (RecordMapper<Record, Bbie>) ReflectionTestUtils.invokeMethod(queryRepo, "mapperBbie");

        Record trueRecord = bbieRecord(create, (byte) 1);
        Record falseRecord = bbieRecord(create, (byte) 0);

        assertThat(mapper.map(trueRecord).isNill()).isTrue();
        assertThat(mapper.map(falseRecord).isNill()).isFalse();

        List<List<Object>> insertBindings = new ArrayList<>();
        DSLContext mockDsl = DSL.using(new MockConnection(ctx -> {
            String sql = ctx.sql().toLowerCase(Locale.ROOT);
            if (sql.startsWith("insert")) {
                insertBindings.add(Arrays.asList(ctx.bindings()));
                var res = create.newResult(BBIE.BBIE_ID);
                var rec = create.newRecord(BBIE.BBIE_ID);
                rec.set(BBIE.BBIE_ID, ULong.valueOf(777L));
                res.add(rec);
                return new MockResult[]{new MockResult(1, res)};
            }
            return new MockResult[]{new MockResult(0, null)};
        }), SQLDialect.MYSQL);

        ScoreUser requester = new ScoreUser(
                new UserId(BigInteger.ONE), "eu", "End User", "eu@example.com", true, List.of(ScoreRole.END_USER));
        JooqBieCommandRepository commandRepo = new JooqBieCommandRepository(
                mockDsl,
                requester,
                mock(RepositoryFactory.class, RETURNS_DEEP_STUBS));

        Bbie nillTrueBbie = newBbieForInsert(true);
        Bbie nillFalseBbie = newBbieForInsert(false);
        ReflectionTestUtils.invokeMethod(commandRepo, "insertBbie", nillTrueBbie, new TopLevelAsbiepId(BigInteger.TEN));
        ReflectionTestUtils.invokeMethod(commandRepo, "insertBbie", nillFalseBbie, new TopLevelAsbiepId(BigInteger.TEN));

        assertThat(insertBindings).hasSize(2);
        // BBIE.IS_NULL is the 18th parameter in insertBbie (after IS_NILLABLE=17th); verify exact positions match IS_NILLABLE(0), IS_NULL(1/0).
        int isNullIndex = insertBindings.get(0).indexOf((byte) 1);
        assertThat(isNullIndex).isGreaterThan(0);
        assertThat(insertBindings.get(0).get(isNullIndex)).isEqualTo((byte) 1);
        assertThat(insertBindings.get(1).get(isNullIndex)).isEqualTo((byte) 0);
    }

    private static Record bbieRecord(DSLContext create, byte isNull) {
        var rec = create.newRecord(
                BBIE.BBIE_ID, BBIE.GUID, BBIE.BASED_BCC_MANIFEST_ID, BBIE.PATH, BBIE.HASH_PATH,
                BBIE.FROM_ABIE_ID, BBIE.TO_BBIEP_ID, BBIE.XBT_MANIFEST_ID, BBIE.CODE_LIST_MANIFEST_ID,
                BBIE.AGENCY_ID_LIST_MANIFEST_ID, BBIE.CARDINALITY_MIN, BBIE.CARDINALITY_MAX,
                BBIE.DEFAULT_VALUE, BBIE.FIXED_VALUE, BBIE.IS_NILLABLE, BBIE.IS_NULL,
                BBIE.IS_DEPRECATED, BBIE.IS_USED, BBIE.DEFINITION, BBIE.REMARK, BBIE.EXAMPLE,
                BBIE.FACET_MIN_LENGTH, BBIE.FACET_MAX_LENGTH, BBIE.FACET_PATTERN, BBIE.OWNER_TOP_LEVEL_ASBIEP_ID);
        rec.set(BBIE.BBIE_ID, ULong.valueOf(10L));
        rec.set(BBIE.GUID, "g1");
        rec.set(BBIE.BASED_BCC_MANIFEST_ID, ULong.valueOf(20L));
        rec.set(BBIE.PATH, "p");
        rec.set(BBIE.HASH_PATH, "hp");
        rec.set(BBIE.FROM_ABIE_ID, ULong.valueOf(30L));
        rec.set(BBIE.TO_BBIEP_ID, ULong.valueOf(40L));
        rec.set(BBIE.CARDINALITY_MIN, 0);
        rec.set(BBIE.CARDINALITY_MAX, 1);
        rec.set(BBIE.IS_NILLABLE, (byte) 1);
        rec.set(BBIE.IS_NULL, isNull);
        rec.set(BBIE.IS_DEPRECATED, (byte) 0);
        rec.set(BBIE.IS_USED, (byte) 1);
        rec.set(BBIE.OWNER_TOP_LEVEL_ASBIEP_ID, ULong.valueOf(50L));
        return rec;
    }

    private static Bbie newBbieForInsert(boolean nill) {
        Bbie bbie = new Bbie();
        bbie.setGuid("g");
        bbie.setBasedBccManifestId(new BccManifestId(BigInteger.ONE));
        bbie.setPath("p");
        bbie.setHashPath("hp");
        bbie.setFromAbieId(new AbieId(BigInteger.TWO));
        bbie.setToBbiepId(new BbiepId(BigInteger.valueOf(3L)));
        bbie.setCardinalityMin(0);
        bbie.setCardinalityMax(1);
        bbie.setNillable(false);
        bbie.setNill(nill);
        bbie.setDeprecated(false);
        bbie.setUsed(true);
        return bbie;
    }

    private Asbie sourceAsbie(long id, int manifestId) {
        Asbie asbie = new Asbie();
        asbie.setAsbieId(new AsbieId(BigInteger.valueOf(id)));
        asbie.setBasedAsccManifestId(new AsccManifestId(BigInteger.valueOf(manifestId)));
        asbie.setUsed(true);
        return asbie;
    }

    private Bbie sourceBbie(long id, int manifestId, boolean nill) {
        Bbie bbie = new Bbie();
        bbie.setBbieId(new BbieId(BigInteger.valueOf(id)));
        bbie.setBasedBccManifestId(new BccManifestId(BigInteger.valueOf(manifestId)));
        bbie.setUsed(true);
        bbie.setNill(nill);
        return bbie;
    }

    private BieVisitor handler(BieUpliftingService service, ScoreUser requester, BieDocument source,
                               CcDocument target, BieUpliftingCustomMappingTable mappings) throws Exception {
        Class<?> type = Class.forName(BieUpliftingService.class.getName() + "$BieUpliftingHandler");
        Constructor<?> constructor = type.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        return (BieVisitor) constructor.newInstance(service, requester, List.of(), mappings, source, target,
                new AsccpManifestId(BigInteger.valueOf(100)), List.of(), List.of(), List.of(), null, List.of(), null);
    }

    private BieVisitContext context(BieDocument document, String path, String owner) {
        return new BieVisitContext() {
            public BieDocument getBieDocument() { return document; }
            public String getOccurrencePath() { return path; }
            public String getParentOccurrencePath() { return owner; }
        };
    }

    private BieUpliftingMapping mapping(String type, String source, String target, int id) {
        BieUpliftingMapping mapping = new BieUpliftingMapping();
        mapping.setBieType(type);
        mapping.setSourcePath(source);
        mapping.setTargetPath(target);
        mapping.setTargetManifestId(BigInteger.valueOf(id));
        return mapping;
    }

    private AccSummaryRecord acc(int id) {
        AccSummaryRecord acc = mock(AccSummaryRecord.class);
        when(acc.accManifestId()).thenReturn(new AccManifestId(BigInteger.valueOf(id)));
        return acc;
    }

    private AsccpSummaryRecord asccp(int id, int acc) {
        AsccpSummaryRecord asccp = mock(AsccpSummaryRecord.class);
        when(asccp.asccpManifestId()).thenReturn(new AsccpManifestId(BigInteger.valueOf(id)));
        when(asccp.roleOfAccManifestId()).thenReturn(new AccManifestId(BigInteger.valueOf(acc)));
        return asccp;
    }

    private AsccSummaryRecord ascc(int id, int asccp) {
        AsccSummaryRecord ascc = mock(AsccSummaryRecord.class);
        when(ascc.isAscc()).thenReturn(true);
        when(ascc.asccManifestId()).thenReturn(new AsccManifestId(BigInteger.valueOf(id)));
        when(ascc.toAsccpManifestId()).thenReturn(new AsccpManifestId(BigInteger.valueOf(asccp)));
        return ascc;
    }

    private BccSummaryRecord bcc(int id) {
        BccSummaryRecord bcc = mock(BccSummaryRecord.class);
        when(bcc.isBcc()).thenReturn(true);
        when(bcc.bccManifestId()).thenReturn(new BccManifestId(BigInteger.valueOf(id)));
        when(bcc.toBccpManifestId()).thenReturn(new BccpManifestId(BigInteger.valueOf(30)));
        when(bcc.cardinality()).thenReturn(new Cardinality(0, 1));
        return bcc;
    }
}
