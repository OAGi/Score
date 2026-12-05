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
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.AsbieRecord;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.AsbiepRecord;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.AsccManifestRecord;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.AsccRecord;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.*;

/**
 * Reset detail of an association must not change the ASBIEP of a reused BIE, which another BIE owns.
 */
class BieEditServiceResetReusedAsbiepTest {

    private static final ULong EDITED_BIE = ULong.valueOf(2);
    private static final ULong REUSED_BIE = ULong.valueOf(7);

    private final ScoreUser requester = new ScoreUser(
            new UserId(BigInteger.ONE), "owner", "Owner", null, true, List.of(ScoreRole.END_USER));

    @Test
    void leavesTheAsbiepOfAReusedBieAloneAndResetsTheAssociation() {
        Reset reset = reset(REUSED_BIE);

        verify(reset.asbiep, never()).setRemark(any());
        verify(reset.asbiep, never()).setBizTerm(any());
        verify(reset.asbiep, never()).setLastUpdatedBy(any());
        verify(reset.asbiep, never()).setLastUpdateTimestamp(any());
        verify(reset.asbiep, never()).update(any(org.jooq.Field[].class));
        verify(reset.asbie).setCardinalityMin(0);
        verify(reset.asbie).setCardinalityMax(1);
        verify(reset.asbie).setDefinition(null);
        verify(reset.asbie).update(ASBIE.CARDINALITY_MIN, ASBIE.CARDINALITY_MAX, ASBIE.DEFINITION,
                ASBIE.IS_NILLABLE, ASBIE.LAST_UPDATED_BY, ASBIE.LAST_UPDATE_TIMESTAMP);
    }

    @Test
    void stillResetsTheAsbiepThatTheEditedBieOwns() {
        Reset reset = reset(EDITED_BIE);

        verify(reset.asbiep).setRemark(null);
        verify(reset.asbiep).setBizTerm(null);
        verify(reset.asbiep).update(ASBIEP.BIZ_TERM, ASBIEP.REMARK, ASBIEP.LAST_UPDATED_BY, ASBIEP.LAST_UPDATE_TIMESTAMP);
        verify(reset.asbie).setDefinition(null);
    }

    /** The class is read-only by default: the method that writes must not be. */
    @Test
    void resetDetailBieRunsInATransactionThatIsNotReadOnly() throws Exception {
        Transactional transactional = BieEditService.class
                .getMethod("resetDetailBIE", ScoreUser.class, ResetDetailBIERequest.class)
                .getAnnotation(Transactional.class);

        assertNotNull(transactional);
        assertFalse(transactional.readOnly());
    }

    private record Reset(AsbieRecord asbie, AsbiepRecord asbiep) {
    }

    private Reset reset(ULong asbiepOwner) {
        DSLContext dsl = mock(DSLContext.class);

        AsbieRecord asbie = mock(AsbieRecord.class);
        when(asbie.getBasedAsccManifestId()).thenReturn(ULong.valueOf(10));
        when(asbie.getToAsbiepId()).thenReturn(ULong.valueOf(20));
        AsbiepRecord asbiep = mock(AsbiepRecord.class);
        when(asbiep.getOwnerTopLevelAsbiepId()).thenReturn(asbiepOwner);
        AsccManifestRecord asccManifest = mock(AsccManifestRecord.class);
        when(asccManifest.getAsccId()).thenReturn(ULong.valueOf(30));
        AsccRecord ascc = mock(AsccRecord.class);
        when(ascc.getCardinalityMin()).thenReturn(0);
        when(ascc.getCardinalityMax()).thenReturn(1);

        returning(dsl, ASBIE, asbie);
        returning(dsl, ASCC_MANIFEST, asccManifest);
        returning(dsl, ASCC, ascc);
        returning(dsl, ASBIEP, asbiep);

        RepositoryFactory repositories = mock(RepositoryFactory.class, RETURNS_DEEP_STUBS);
        TopLevelAsbiepSummaryRecord topLevelAsbiep = mock(TopLevelAsbiepSummaryRecord.class, RETURNS_DEEP_STUBS);
        when(topLevelAsbiep.owner().userId()).thenReturn(requester.userId());
        when(topLevelAsbiep.state()).thenReturn(BieState.WIP);
        when(topLevelAsbiep.topLevelAsbiepId()).thenReturn(new TopLevelAsbiepId(EDITED_BIE.toBigInteger()));
        when(topLevelAsbiep.basedTopLevelAsbiepId()).thenReturn(null);
        when(repositories.topLevelAsbiepQueryRepository(requester).getTopLevelAsbiepSummary(any()))
                .thenReturn(topLevelAsbiep);

        BieEditService service = new BieEditService();
        ReflectionTestUtils.setField(service, "dslContext", dsl);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);

        ResetDetailBIERequest request = new ResetDetailBIERequest();
        request.setTopLevelAsbiepId(new TopLevelAsbiepId(EDITED_BIE.toBigInteger()));
        request.setBieType("ASBIEP");
        request.setPath("path");
        service.resetDetailBIE(requester, request);
        return new Reset(asbie, asbiep);
    }

    @SuppressWarnings("unchecked")
    private static <R extends org.jooq.Record> void returning(DSLContext dsl, org.jooq.Table<R> table, R record) {
        SelectWhereStep<R> from = mock(SelectWhereStep.class);
        SelectConditionStep<R> where = mock(SelectConditionStep.class);
        when(dsl.selectFrom(table)).thenReturn(from);
        when(from.where(any(Condition.class))).thenReturn(where);
        when(where.fetchOne()).thenReturn(record);
    }
}
