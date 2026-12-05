package org.oagi.score.gateway.http.api.cc_management.repository.jooq;

import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.cc_management.model.CcListTypes;
import org.oagi.score.gateway.http.api.cc_management.repository.criteria.CcListFilterCriteria;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.release_management.repository.ReleaseQueryRepository;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The data types of a list can be narrowed to the BDTs, which is what a BCCP can be created on, or to the CDTs.
 */
class CcListDtKindFilterTest {

    private static final ReleaseId RELEASE_ID = new ReleaseId(BigInteger.ONE);

    private static final String BASED = "`dt_manifest`.`based_dt_manifest_id` is ";

    private List<String> listSql(Boolean bdt) {
        List<String> sql = new ArrayList<>();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class, org.mockito.Mockito.RETURNS_DEEP_STUBS);
        ReleaseQueryRepository releaseQuery = mock(ReleaseQueryRepository.class);
        ReleaseSummaryRecord release = mock(ReleaseSummaryRecord.class);
        when(release.releaseId()).thenReturn(RELEASE_ID);
        when(releaseQuery.getIncludedReleaseSummaryList(any())).thenReturn(Set.of(release));
        when(repositoryFactory.releaseQueryRepository(any())).thenReturn(releaseQuery);

        JooqCcQueryRepository repo = new JooqCcQueryRepository(
                DSL.using(new MockConnection(ctx -> {
                    sql.add(ctx.sql().toLowerCase(Locale.ROOT));
                    var create = DSL.using(SQLDialect.MYSQL);
                    var count = DSL.field("c", Integer.class);
                    var result = create.newResult(count);
                    var record = create.newRecord(count);
                    record.value1(0);
                    result.add(record);
                    return new MockResult[]{new MockResult(1, result)};
                }), SQLDialect.MYSQL), null, repositoryFactory);

        try {
            repo.getCcList(CcListFilterCriteria.builder(RELEASE_ID)
                    .types(CcListTypes.fromString("DT"))
                    .bdt(bdt)
                    .build(), new PageRequest(0, 10, List.of()));
        } catch (RuntimeException ignored) {
            // mapping the mocked rows is not under test; the issued statements are
        }
        return sql;
    }

    @Test
    void bdtListsOnlyDataTypesWithABasedOne() {
        List<String> sql = listSql(true);

        assertTrue(sql.stream().anyMatch(s -> s.contains(BASED + "not null")), sql.toString());
    }

    @Test
    void cdtListsOnlyDataTypesWithoutABasedOne() {
        List<String> sql = listSql(false);

        assertTrue(sql.stream().anyMatch(s -> s.contains(BASED + "null")), sql.toString());
    }

    @Test
    void withoutAKindBothAreListed() {
        List<String> sql = listSql((Boolean) null);

        assertFalse(sql.isEmpty());
        assertTrue(sql.stream().noneMatch(s -> s.contains(BASED)), sql.toString());
    }
}
