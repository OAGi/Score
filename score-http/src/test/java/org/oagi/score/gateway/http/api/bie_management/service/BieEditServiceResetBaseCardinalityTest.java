package org.oagi.score.gateway.http.api.bie_management.service;

import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.SelectConditionStep;
import org.jooq.SelectWhereStep;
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
import org.oagi.score.gateway.http.api.xbt_management.model.XbtManifestId;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.BbieRecord;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.BbiepRecord;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.BBIE;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.BBIEP;

/**
 * Reset detail must not make an inherited BIE looser than its base BIE.
 */
class BieEditServiceResetBaseCardinalityTest {

    private final ScoreUser requester = new ScoreUser(
            new UserId(BigInteger.ONE), "owner", "Owner", null, true, List.of(ScoreRole.END_USER));

    @Test
    void keepsTheMinimumAndMaximumOfTheBaseBie() {
        BbieRecord bbie = reset(new Cardinality(0, -1), new Cardinality(1, 3));

        verify(bbie).setCardinalityMin(1);
        verify(bbie).setCardinalityMax(3);
    }

    @Test
    void keepsAProhibitedBaseBie() {
        BbieRecord bbie = reset(new Cardinality(0, 1), new Cardinality(0, 0));

        verify(bbie, atLeastOnce()).setCardinalityMax(0);
    }

    @Test
    void keepsTheCoreComponentCardinalityUnderAnUnrestrictedBaseBie() {
        BbieRecord bbie = reset(new Cardinality(0, 1), new Cardinality(0, -1));

        verify(bbie, times(2)).setCardinalityMin(0);
        verify(bbie, times(2)).setCardinalityMax(1);
    }

    @Test
    void keepsTheLengthsOfTheBaseBie() {
        BbieRecord bbie = reset(new Cardinality(0, 1), new Cardinality(0, 1), ULong.valueOf(2), ULong.valueOf(10));

        verify(bbie).setFacetMinLength(ULong.valueOf(2));
        verify(bbie).setFacetMaxLength(ULong.valueOf(10));
    }

    private BbieRecord reset(Cardinality ccCardinality, Cardinality baseCardinality) {
        return reset(ccCardinality, baseCardinality, null, null);
    }

    private BbieRecord reset(Cardinality ccCardinality, Cardinality baseCardinality,
                             ULong baseMinLength, ULong baseMaxLength) {
        DSLContext dsl = mock(DSLContext.class);

        BbieRecord bbie = mock(BbieRecord.class);
        when(bbie.getBasedBccManifestId()).thenReturn(ULong.valueOf(10));
        when(bbie.getHashPath()).thenReturn("hash");
        when(bbie.getCardinalityMin()).thenReturn(ccCardinality.min());
        when(bbie.getCardinalityMax()).thenReturn(ccCardinality.max());
        BbieRecord baseBbie = mock(BbieRecord.class);
        when(baseBbie.getCardinalityMin()).thenReturn(baseCardinality.min());
        when(baseBbie.getCardinalityMax()).thenReturn(baseCardinality.max());
        when(baseBbie.getFacetMinLength()).thenReturn(baseMinLength);
        when(baseBbie.getFacetMaxLength()).thenReturn(baseMaxLength);

        @SuppressWarnings("unchecked")
        SelectWhereStep<BbieRecord> bbieFrom = mock(SelectWhereStep.class);
        @SuppressWarnings("unchecked")
        SelectConditionStep<BbieRecord> bbieWhere = mock(SelectConditionStep.class);
        when(dsl.selectFrom(BBIE)).thenReturn(bbieFrom);
        when(bbieFrom.where(any(Condition.class))).thenReturn(bbieWhere);
        // the node of the edited BIE is read first, then the same node of the base BIE
        when(bbieWhere.fetchOne()).thenReturn(bbie, baseBbie);

        @SuppressWarnings("unchecked")
        SelectWhereStep<BbiepRecord> bbiepFrom = mock(SelectWhereStep.class);
        @SuppressWarnings("unchecked")
        SelectConditionStep<BbiepRecord> bbiepWhere = mock(SelectConditionStep.class);
        when(dsl.selectFrom(BBIEP)).thenReturn(bbiepFrom);
        when(bbiepFrom.where(any(Condition.class))).thenReturn(bbiepWhere);
        when(bbiepWhere.fetchOne()).thenReturn(mock(BbiepRecord.class));

        RepositoryFactory repositories = mock(RepositoryFactory.class, RETURNS_DEEP_STUBS);
        TopLevelAsbiepSummaryRecord topLevelAsbiep = mock(TopLevelAsbiepSummaryRecord.class, RETURNS_DEEP_STUBS);
        when(topLevelAsbiep.owner().userId()).thenReturn(requester.userId());
        when(topLevelAsbiep.state()).thenReturn(BieState.WIP);
        when(topLevelAsbiep.topLevelAsbiepId()).thenReturn(new TopLevelAsbiepId(BigInteger.TWO));
        when(topLevelAsbiep.basedTopLevelAsbiepId()).thenReturn(new TopLevelAsbiepId(BigInteger.ONE));
        when(repositories.topLevelAsbiepQueryRepository(requester).getTopLevelAsbiepSummary(any()))
                .thenReturn(topLevelAsbiep);

        BccSummaryRecord bcc = mock(BccSummaryRecord.class);
        when(bcc.cardinality()).thenReturn(ccCardinality);
        when(repositories.accQueryRepository(requester).getBccSummary(any())).thenReturn(bcc);
        DtAwdPriSummaryRecord awdPri = mock(DtAwdPriSummaryRecord.class);
        when(awdPri.xbtManifestId()).thenReturn(new XbtManifestId(BigInteger.ONE));
        when(repositories.dtQueryRepository(requester).getDefaultDtAwdPriSummary(any())).thenReturn(awdPri);

        BieEditService service = new BieEditService();
        ReflectionTestUtils.setField(service, "dslContext", dsl);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);

        ResetDetailBIERequest request = new ResetDetailBIERequest();
        request.setTopLevelAsbiepId(new TopLevelAsbiepId(BigInteger.TWO));
        request.setBieType("BBIEP");
        request.setPath("path");
        service.resetDetailBIE(requester, request);
        return bbie;
    }
}
