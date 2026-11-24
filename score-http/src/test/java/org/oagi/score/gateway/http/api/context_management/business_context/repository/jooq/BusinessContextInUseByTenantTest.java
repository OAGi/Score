package org.oagi.score.gateway.http.api.context_management.business_context.repository.jooq;

import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextId;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigInteger;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

/**
 * A business context that a Tenant includes is in use, so it cannot be discarded
 * (otherwise the delete violates the foreign key from {@code tenant_business_ctx}).
 */
class BusinessContextInUseByTenantTest {

    private static final BusinessContextId ID = new BusinessContextId(BigInteger.valueOf(7));

    /** Answers "exists" only for statements that read the given table. */
    private boolean isUsedWhenRowsExistIn(String table) {
        var create = DSL.using(SQLDialect.MYSQL);
        var repo = new JooqBusinessContextQueryRepository(DSL.using(new MockConnection(ctx -> {
            boolean exists = ctx.sql().toLowerCase(Locale.ROOT).contains("`" + table + "`");
            var field = DSL.field("e", Boolean.class);
            var result = create.newResult(field);
            var record = create.newRecord(field);
            record.value1(exists);
            result.add(record);
            return new MockResult[]{new MockResult(1, result)};
        }), SQLDialect.MYSQL), null, mock(RepositoryFactory.class, RETURNS_DEEP_STUBS));
        return repo.isBusinessContextUsed(ID);
    }

    @Test
    void aBusinessContextInATenantIsInUse() {
        assertTrue(isUsedWhenRowsExistIn("tenant_business_ctx"));
    }

    @Test
    void aBusinessContextAssignedToABieIsInUse() {
        assertTrue(isUsedWhenRowsExistIn("biz_ctx_assignment"));
    }

    @Test
    void aBusinessContextInNeitherIsNotInUse() {
        assertFalse(isUsedWhenRowsExistIn("no_such_table"));
    }

}
