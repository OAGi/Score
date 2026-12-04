package org.oagi.score.gateway.http.api.log_management.repository;

import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.SortField;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.log_management.controller.payload.LogListRequest;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.Sort;
import org.oagi.score.gateway.http.common.model.SortDirection;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.LOG;

/**
 * Guards the History list column sort (issue #5): `getLogByReference` used to hard-code
 * `ORDER BY LOG_ID DESC` regardless of the sort the UI requested (`orderFields`).
 *
 * <p>Renders the SQL of an ORDER BY built from {@code orderFields} (no DB) and asserts the
 * requested column, not {@code log_id desc}, drives the sort.
 */
class LogRepositoryTest {

    private static LogRepository repository() {
        DSLContext dslContext = DSL.using(SQLDialect.MYSQL);
        return new LogRepository(dslContext, new RepositoryFactory(dslContext));
    }

    private static PageRequest withSort(String field, SortDirection direction) {
        return new PageRequest(0, 10, List.of(new Sort(field, direction)));
    }

    private static String sql(List<SortField<?>> orderFields) {
        DSLContext dslContext = DSL.using(SQLDialect.MYSQL);
        return dslContext.select(LOG.LOG_ID).from(LOG).orderBy(orderFields).getSQL()
                .toLowerCase().replace("`", "");
    }

    @Test
    void leavesTheIgnoredRowsOutOfBothTheCountAndTheList() {
        List<String> statements = new ArrayList<>();
        DSLContext dslContext = DSL.using(new MockConnection(context -> {
            statements.add(context.sql().toLowerCase().replace("`", "") + " " + Arrays.toString(context.bindings()));
            return new MockResult[]{new MockResult(0, DSL.using(SQLDialect.MYSQL).newResult(LOG.LOG_ID))};
        }), SQLDialect.MYSQL);
        LogListRequest request = new LogListRequest();
        request.setReference("reference");
        request.setPageRequest(withSort("revisionNum", SortDirection.ASC));

        new LogRepository(dslContext, new RepositoryFactory(dslContext)).getLogByReference(request);

        assertThat(statements).hasSize(2).allSatisfy(statement -> assertThat(statement)
                .contains("log.log_action <> ?").contains("IGNORE"));
    }

    @Test
    void ordersByTheRequestedColumn_insteadOfAlwaysLogIdDesc() {
        String generatedSql = sql(repository().orderFields(withSort("revisionNum", SortDirection.ASC)));

        assertThat(generatedSql).contains("order by log.revision_num asc");
    }

    @Test
    void endsARequestedSortWithTheUniqueKey_soThatPagesNeitherRepeatNorSkipRows() {
        for (String field : List.of("commit", "revisionNum", "revisionAction", "loginId", "creationTimestamp")) {
            for (SortDirection direction : SortDirection.values()) {
                assertThat(sql(repository().orderFields(withSort(field, direction)))).endsWith("log.log_id desc");
            }
        }
    }

    @Test
    void ordersTheRowsOfARevisionByTheirTrackingNumber_inTheRequestedDirection() {
        assertThat(sql(repository().orderFields(withSort("revisionNum", SortDirection.ASC))))
                .contains("revision_num asc, log.revision_tracking_num asc, log.log_id desc");
        assertThat(sql(repository().orderFields(withSort("revisionNum", SortDirection.DESC))))
                .contains("revision_num desc, log.revision_tracking_num desc, log.log_id desc");
    }

    @Test
    void mapsEachSortableColumnToItsUnderlyingField() {
        assertThat(sql(repository().orderFields(withSort("commit", SortDirection.DESC)))).contains("hash desc");
        assertThat(sql(repository().orderFields(withSort("revisionAction", SortDirection.ASC)))).contains("log_action asc");
        assertThat(sql(repository().orderFields(withSort("loginId", SortDirection.ASC)))).contains("login_id asc");
        assertThat(sql(repository().orderFields(withSort("creationTimestamp", SortDirection.DESC)))).contains("creation_timestamp desc");
    }

    @Test
    void defaultsToLogIdDesc_whenNoSortOrAnUnknownColumnIsRequested() {
        assertThat(sql(repository().orderFields(new PageRequest(0, 10, List.of())))).contains("log_id desc");
        assertThat(sql(repository().orderFields(withSort("unknown", SortDirection.ASC)))).contains("log_id desc");
    }
}
