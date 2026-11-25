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
import org.oagi.score.gateway.http.api.cc_management.model.ValueConstraint;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpSummaryRecord;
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
 * Reset detail must give a BBIE the value constraint that a new BBIE starts with.
 */
class BieEditServiceResetValueConstraintTest {

    private final ScoreUser requester = new ScoreUser(
            new UserId(BigInteger.ONE), "owner", "Owner", null, true, List.of(ScoreRole.END_USER));

    @Test
    void restoresTheDefaultValueOfTheBcc() {
        BbieRecord bbie = reset(new ValueConstraint("en-US", null), new ValueConstraint(null, "ignored"));

        verify(bbie).setDefaultValue("en-US");
        verify(bbie).setFixedValue(null);
    }

    @Test
    void fallsBackToTheValueConstraintOfTheBccp() {
        BbieRecord bbie = reset(null, new ValueConstraint(null, "fixed"));

        verify(bbie).setDefaultValue(null);
        verify(bbie).setFixedValue("fixed");
    }

    private BbieRecord reset(ValueConstraint bccConstraint, ValueConstraint bccpConstraint) {
        DSLContext dsl = mock(DSLContext.class);
        BbieRecord bbie = mock(BbieRecord.class);
        when(bbie.getBasedBccManifestId()).thenReturn(ULong.valueOf(10));
        stubFetch(dsl, BBIE, bbie);
        stubFetch(dsl, BBIEP, mock(BbiepRecord.class));

        RepositoryFactory repositories = mock(RepositoryFactory.class, RETURNS_DEEP_STUBS);
        TopLevelAsbiepSummaryRecord topLevelAsbiep = mock(TopLevelAsbiepSummaryRecord.class, RETURNS_DEEP_STUBS);
        when(topLevelAsbiep.owner().userId()).thenReturn(requester.userId());
        when(topLevelAsbiep.state()).thenReturn(BieState.WIP);
        when(topLevelAsbiep.topLevelAsbiepId()).thenReturn(new TopLevelAsbiepId(BigInteger.ONE));
        // Not an inherited BIE, so there is no base cardinality to keep within.
        when(topLevelAsbiep.basedTopLevelAsbiepId()).thenReturn(null);
        when(repositories.topLevelAsbiepQueryRepository(requester).getTopLevelAsbiepSummary(any()))
                .thenReturn(topLevelAsbiep);

        BccSummaryRecord bcc = mock(BccSummaryRecord.class);
        when(bcc.cardinality()).thenReturn(new Cardinality(0, 1));
        when(bcc.valueConstraint()).thenReturn(bccConstraint);
        when(repositories.accQueryRepository(requester).getBccSummary(any())).thenReturn(bcc);
        BccpSummaryRecord bccp = mock(BccpSummaryRecord.class);
        when(bccp.valueConstraint()).thenReturn(bccpConstraint);
        when(repositories.bccpQueryRepository(requester).getBccpSummary(any())).thenReturn(bccp);
        DtAwdPriSummaryRecord awdPri = mock(DtAwdPriSummaryRecord.class);
        when(awdPri.xbtManifestId()).thenReturn(new XbtManifestId(BigInteger.ONE));
        when(repositories.dtQueryRepository(requester).getDefaultDtAwdPriSummary(any())).thenReturn(awdPri);

        BieEditService service = new BieEditService();
        ReflectionTestUtils.setField(service, "dslContext", dsl);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);

        ResetDetailBIERequest request = new ResetDetailBIERequest();
        request.setTopLevelAsbiepId(new TopLevelAsbiepId(BigInteger.ONE));
        request.setBieType("BBIEP");
        request.setPath("path");
        service.resetDetailBIE(requester, request);
        return bbie;
    }

    @SuppressWarnings("unchecked")
    private static <R extends TableRecord<R>> void stubFetch(DSLContext dsl, org.jooq.Table<R> table, R record) {
        SelectWhereStep<R> from = mock(SelectWhereStep.class);
        SelectConditionStep<R> where = mock(SelectConditionStep.class);
        when(dsl.selectFrom(table)).thenReturn(from);
        when(from.where(any(Condition.class))).thenReturn(where);
        when(where.fetchOne()).thenReturn(record);
    }
}
