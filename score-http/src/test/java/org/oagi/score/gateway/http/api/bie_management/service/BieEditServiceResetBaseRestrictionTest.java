package org.oagi.score.gateway.http.api.bie_management.service;

import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.SelectConditionStep;
import org.jooq.SelectWhereStep;
import org.jooq.TableRecord;
import org.jooq.types.ULong;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bie_edit.ResetDetailBIERequest;
import org.oagi.score.gateway.http.api.cc_management.model.Cardinality;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScDetailsRecord;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtManifestId;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.BbieRecord;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.BbieScRecord;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.BbiepRecord;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.*;

/**
 * Reset detail in an inherited BIE must keep the value restrictions of its base BIE.
 */
class BieEditServiceResetBaseRestrictionTest {

    private final ScoreUser requester = new ScoreUser(
            new UserId(BigInteger.ONE), "owner", "Owner", null, true, List.of(ScoreRole.END_USER));

    @Test
    void keepsTheRestrictionsOfTheBaseBbie() {
        BbieRecord bbie = mock(BbieRecord.class);
        when(bbie.getBasedBccManifestId()).thenReturn(ULong.valueOf(10));
        when(bbie.getHashPath()).thenReturn("hash");
        BbieRecord baseBbie = mock(BbieRecord.class);
        when(baseBbie.getFixedValue()).thenReturn("5");
        when(baseBbie.getFacetPattern()).thenReturn("[0-9]");
        when(baseBbie.getCodeListManifestId()).thenReturn(ULong.valueOf(7));
        when(baseBbie.getIsNillable()).thenReturn((byte) 1);
        when(baseBbie.getIsNull()).thenReturn((byte) 1);

        DSLContext dsl = mock(DSLContext.class);
        // the node of the edited BIE is read first, then the same node of the base BIE
        stubFetch(dsl, BBIE, bbie, baseBbie);
        stubFetch(dsl, BBIEP, mock(BbiepRecord.class));

        RepositoryFactory repositories = repositories();
        BccSummaryRecord bcc = mock(BccSummaryRecord.class);
        when(bcc.cardinality()).thenReturn(new Cardinality(0, 1));
        when(repositories.accQueryRepository(requester).getBccSummary(any())).thenReturn(bcc);
        DtAwdPriSummaryRecord awdPri = mock(DtAwdPriSummaryRecord.class);
        when(awdPri.xbtManifestId()).thenReturn(new XbtManifestId(BigInteger.ONE));
        when(repositories.dtQueryRepository(requester).getDefaultDtAwdPriSummary(any())).thenReturn(awdPri);

        reset(dsl, repositories, "BBIEP");

        verify(bbie).setFixedValue("5");
        verify(bbie, atLeastOnce()).setDefaultValue(null);
        verify(bbie).setFacetPattern("[0-9]");
        // the value domain of the Data Type is set first, then the one of the base BIE replaces it
        var order = inOrder(bbie);
        order.verify(bbie).setXbtManifestId(ULong.valueOf(1));
        order.verify(bbie).setXbtManifestId(null);
        verify(bbie).setCodeListManifestId(ULong.valueOf(7));
        verify(bbie).setIsNillable((byte) 1);
        verify(bbie).setIsNull((byte) 1);
    }

    @Test
    void doesNotMakeTheBbieNillableWhenTheBaseBbieIsNot() {
        BbieRecord bbie = mock(BbieRecord.class);
        when(bbie.getBasedBccManifestId()).thenReturn(ULong.valueOf(10));
        when(bbie.getHashPath()).thenReturn("hash");
        BbieRecord baseBbie = mock(BbieRecord.class);
        when(baseBbie.getIsNillable()).thenReturn((byte) 0);

        DSLContext dsl = mock(DSLContext.class);
        stubFetch(dsl, BBIE, bbie, baseBbie);
        stubFetch(dsl, BBIEP, mock(BbiepRecord.class));

        RepositoryFactory repositories = repositories();
        BccSummaryRecord bcc = mock(BccSummaryRecord.class);
        when(bcc.cardinality()).thenReturn(new Cardinality(0, 1));
        when(bcc.nillable()).thenReturn(true);
        when(repositories.accQueryRepository(requester).getBccSummary(any())).thenReturn(bcc);
        DtAwdPriSummaryRecord awdPri = mock(DtAwdPriSummaryRecord.class);
        when(awdPri.xbtManifestId()).thenReturn(new XbtManifestId(BigInteger.ONE));
        when(repositories.dtQueryRepository(requester).getDefaultDtAwdPriSummary(any())).thenReturn(awdPri);

        reset(dsl, repositories, "BBIEP");

        // the Core Component is nillable, then the base BIE, which is not, takes it back
        var order = inOrder(bbie);
        order.verify(bbie).setIsNillable((byte) 1);
        order.verify(bbie).setIsNillable((byte) 0);
        order.verify(bbie, never()).setIsNillable((byte) 1);
    }

    @Test
    void keepsTheRestrictionsOfTheBaseBbieSc() {
        BbieScRecord bbieSc = mock(BbieScRecord.class);
        when(bbieSc.getBasedDtScManifestId()).thenReturn(ULong.valueOf(10));
        when(bbieSc.getHashPath()).thenReturn("hash");
        BbieScRecord baseBbieSc = mock(BbieScRecord.class);
        when(baseBbieSc.getDefaultValue()).thenReturn("en");
        when(baseBbieSc.getFacetPattern()).thenReturn("[a-z]+");
        when(baseBbieSc.getAgencyIdListManifestId()).thenReturn(ULong.valueOf(8));

        DSLContext dsl = mock(DSLContext.class);
        stubFetch(dsl, BBIE_SC, bbieSc, baseBbieSc);

        RepositoryFactory repositories = repositories();
        DtScDetailsRecord dtSc = mock(DtScDetailsRecord.class);
        when(dtSc.cardinality()).thenReturn(new Cardinality(0, 1));
        when(repositories.dtQueryRepository(requester).getDtScDetails(any())).thenReturn(dtSc);
        DtScAwdPriSummaryRecord awdPri = mock(DtScAwdPriSummaryRecord.class);
        when(awdPri.xbtManifestId()).thenReturn(new XbtManifestId(BigInteger.ONE));
        when(repositories.dtQueryRepository(requester).getDefaultDtScAwdPriSummary(any())).thenReturn(awdPri);

        reset(dsl, repositories, "BBIE_SC");

        verify(bbieSc).setDefaultValue("en");
        verify(bbieSc, atLeastOnce()).setFixedValue(null);
        verify(bbieSc).setFacetPattern("[a-z]+");
        var order = inOrder(bbieSc);
        order.verify(bbieSc).setXbtManifestId(ULong.valueOf(1));
        order.verify(bbieSc).setXbtManifestId(null);
        verify(bbieSc).setAgencyIdListManifestId(ULong.valueOf(8));
    }

    private RepositoryFactory repositories() {
        RepositoryFactory repositories = mock(RepositoryFactory.class, RETURNS_DEEP_STUBS);
        TopLevelAsbiepSummaryRecord topLevelAsbiep = mock(TopLevelAsbiepSummaryRecord.class, RETURNS_DEEP_STUBS);
        when(topLevelAsbiep.owner().userId()).thenReturn(requester.userId());
        when(topLevelAsbiep.state()).thenReturn(BieState.WIP);
        when(topLevelAsbiep.topLevelAsbiepId()).thenReturn(new TopLevelAsbiepId(BigInteger.TWO));
        when(topLevelAsbiep.basedTopLevelAsbiepId()).thenReturn(new TopLevelAsbiepId(BigInteger.ONE));
        when(repositories.topLevelAsbiepQueryRepository(requester).getTopLevelAsbiepSummary(any()))
                .thenReturn(topLevelAsbiep);
        return repositories;
    }

    @SuppressWarnings("unchecked")
    private static <R extends TableRecord<R>> void stubFetch(DSLContext dsl, org.jooq.Table<R> table,
                                                             R first, R... next) {
        SelectWhereStep<R> from = mock(SelectWhereStep.class);
        SelectConditionStep<R> where = mock(SelectConditionStep.class);
        when(dsl.selectFrom(table)).thenReturn(from);
        when(from.where(any(Condition.class))).thenReturn(where);
        when(where.fetchOne()).thenReturn(first, next);
    }

    private void reset(DSLContext dsl, RepositoryFactory repositories, String bieType) {
        BieEditService service = new BieEditService();
        ReflectionTestUtils.setField(service, "dslContext", dsl);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);

        ResetDetailBIERequest request = new ResetDetailBIERequest();
        request.setTopLevelAsbiepId(new TopLevelAsbiepId(BigInteger.TWO));
        request.setBieType(bieType);
        request.setPath("path");
        service.resetDetailBIE(requester, request);
    }
}
