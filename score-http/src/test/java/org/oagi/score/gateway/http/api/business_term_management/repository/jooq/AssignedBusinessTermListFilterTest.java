package org.oagi.score.gateway.http.api.business_term_management.repository.jooq;

import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.business_term_management.repository.criteria.AssignedBusinessTermListFilterCriteria;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

class AssignedBusinessTermListFilterTest {

    @Test
    void filtersBothKindsOfAssignmentByTheExternalReferenceUri() {
        List<String> statements = new ArrayList<>();
        List<Object> bound = new ArrayList<>();
        var repository = new JooqBusinessTermQueryRepository(DSL.using(new MockConnection(context -> {
            statements.add(context.sql().toLowerCase(Locale.ROOT).replace("`", "").replace("oagi.", ""));
            if (statements.size() == 1) {
                bound.addAll(java.util.Arrays.asList(context.bindings()));
            }
            return new MockResult[]{new MockResult(0, DSL.using(SQLDialect.MYSQL).newResult())};
        }), SQLDialect.MYSQL), mock(ScoreUser.class), mock(RepositoryFactory.class, RETURNS_DEEP_STUBS));

        try {
            repository.getAssignedBusinessTermList(new AssignedBusinessTermListFilterCriteria(
                    null, null, null, null, null, null, null, "http://example.com/term", null, null),
                    new PageRequest(0, 10, List.of()));
        } catch (RuntimeException ignored) {
            // The mocked connection returns no rows; only the statements it received matter here.
        }

        assertThat(statements).isNotEmpty();
        // One binding for the ASBIE branch and one for the BBIE branch.
        assertThat(bound).filteredOn(value -> String.valueOf(value).contains("example")).hasSizeGreaterThanOrEqualTo(2);
    }
}
