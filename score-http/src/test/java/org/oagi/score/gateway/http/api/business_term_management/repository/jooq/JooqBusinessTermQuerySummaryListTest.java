package org.oagi.score.gateway.http.api.business_term_management.repository.jooq;

import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockDataProvider;
import org.jooq.tools.jdbc.MockExecuteContext;
import org.jooq.tools.jdbc.MockResult;
import org.jooq.types.ULong;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieId;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieId;
import org.oagi.score.gateway.http.api.business_term_management.model.AssignedBusinessTermSummaryRecord;
import org.oagi.score.gateway.http.api.business_term_management.model.BusinessTermId;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.ASBIE_BIZTERM;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.ASCC_BIZTERM;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.BBIE_BIZTERM;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.BCC_BIZTERM;

class JooqBusinessTermQuerySummaryListTest {

    private final ScoreUser requester = new ScoreUser(
            new UserId(BigInteger.ONE), "eu", "End User", "eu@example.com", true, List.of(ScoreRole.END_USER));

    private static final class SummaryMockProvider implements MockDataProvider {
        final List<String> executedSql = new ArrayList<>();

        @Override
        public MockResult[] execute(MockExecuteContext ctx) {
            String sql = ctx.sql().toLowerCase(Locale.ROOT);
            executedSql.add(sql);
            DSLContext create = DSL.using(SQLDialect.MYSQL);

            if (sql.contains("from `asbie_bizterm`") || sql.contains("from `oagi`.`asbie_bizterm`")) {
                var result = create.newResult(
                        ASBIE_BIZTERM.ASBIE_ID,
                        ASCC_BIZTERM.BUSINESS_TERM_ID,
                        ASBIE_BIZTERM.PRIMARY_INDICATOR,
                        ASBIE_BIZTERM.TYPE_CODE);
                var rec = create.newRecord(
                        ASBIE_BIZTERM.ASBIE_ID,
                        ASCC_BIZTERM.BUSINESS_TERM_ID,
                        ASBIE_BIZTERM.PRIMARY_INDICATOR,
                        ASBIE_BIZTERM.TYPE_CODE);
                rec.set(ASBIE_BIZTERM.ASBIE_ID, ULong.valueOf(10L));
                rec.set(ASCC_BIZTERM.BUSINESS_TERM_ID, ULong.valueOf(100L));
                rec.set(ASBIE_BIZTERM.PRIMARY_INDICATOR, (byte) 1);
                rec.set(ASBIE_BIZTERM.TYPE_CODE, "EDI");
                result.add(rec);
                return new MockResult[]{new MockResult(1, result)};
            }

            if (sql.contains("from `bbie_bizterm`") || sql.contains("from `oagi`.`bbie_bizterm`")) {
                var result = create.newResult(
                        BBIE_BIZTERM.BBIE_ID,
                        BCC_BIZTERM.BUSINESS_TERM_ID,
                        BBIE_BIZTERM.PRIMARY_INDICATOR,
                        BBIE_BIZTERM.TYPE_CODE);
                var rec = create.newRecord(
                        BBIE_BIZTERM.BBIE_ID,
                        BCC_BIZTERM.BUSINESS_TERM_ID,
                        BBIE_BIZTERM.PRIMARY_INDICATOR,
                        BBIE_BIZTERM.TYPE_CODE);
                rec.set(BBIE_BIZTERM.BBIE_ID, ULong.valueOf(20L));
                rec.set(BCC_BIZTERM.BUSINESS_TERM_ID, ULong.valueOf(200L));
                rec.set(BBIE_BIZTERM.PRIMARY_INDICATOR, (byte) 0);
                rec.set(BBIE_BIZTERM.TYPE_CODE, null);
                result.add(rec);
                return new MockResult[]{new MockResult(1, result)};
            }

            return new MockResult[]{new MockResult(0, null)};
        }
    }

    private JooqBusinessTermQueryRepository repo(SummaryMockProvider provider) {
        return new JooqBusinessTermQueryRepository(
                DSL.using(new MockConnection(provider), SQLDialect.MYSQL),
                requester,
                null);
    }

    @Test
    void returnsEmptyWithoutQueriesWhenInputsAreEmpty() {
        SummaryMockProvider provider = new SummaryMockProvider();

        List<AssignedBusinessTermSummaryRecord> result =
                repo(provider).getAssignedBusinessTermSummaryList(List.of(), List.of());

        assertTrue(result.isEmpty());
        assertTrue(provider.executedSql.isEmpty());
    }

    @Test
    void queriesAndMapsAsbieAndBbieAssignedBusinessTerms() {
        SummaryMockProvider provider = new SummaryMockProvider();

        List<AssignedBusinessTermSummaryRecord> result = repo(provider).getAssignedBusinessTermSummaryList(
                List.of(new AsbieId(BigInteger.TEN)),
                List.of(new BbieId(BigInteger.valueOf(20))));

        assertEquals(2, provider.executedSql.size());
        assertEquals(2, result.size());

        AssignedBusinessTermSummaryRecord asbieSummary = result.get(0);
        assertEquals(BigInteger.TEN, asbieSummary.bieId());
        assertEquals("ASBIE", asbieSummary.bieType());
        assertEquals(new BusinessTermId(BigInteger.valueOf(100)), asbieSummary.businessTermId());
        assertTrue(asbieSummary.primaryIndicator());
        assertEquals("EDI", asbieSummary.typeCode());

        AssignedBusinessTermSummaryRecord bbieSummary = result.get(1);
        assertEquals(BigInteger.valueOf(20), bbieSummary.bieId());
        assertEquals("BBIE", bbieSummary.bieType());
        assertEquals(new BusinessTermId(BigInteger.valueOf(200)), bbieSummary.businessTermId());
        assertFalse(bbieSummary.primaryIndicator());
        assertNull(bbieSummary.typeCode());
    }

    @Test
    void skipsBbieQueryWhenOnlyAsbieIdsProvided() {
        SummaryMockProvider provider = new SummaryMockProvider();

        List<AssignedBusinessTermSummaryRecord> result = repo(provider).getAssignedBusinessTermSummaryList(
                List.of(new AsbieId(BigInteger.TEN)),
                List.of());

        assertEquals(1, provider.executedSql.size());
        assertTrue(provider.executedSql.get(0).contains("asbie_bizterm"));
        assertEquals(1, result.size());
    }
}
