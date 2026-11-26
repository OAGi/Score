package org.oagi.score.gateway.http.api.account_management.repository.jooq;

import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.TableField;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.common.repository.jooq.entity.DefaultSchema;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.*;

class AccountReferencesTest {

    /** How the columns that hold a user are named, with or without a foreign key. */
    private static final Pattern USER_COLUMN = Pattern.compile(".*_by|(.*_)?user_id|sender_id|recipient_id");

    /** Named like them, but not a reference to `app_user`. */
    private static final Set<TableField<?, ?>> OTHER_IDS = Set.of(
            APP_USER.APP_USER_ID,
            APP_OAUTH2_USER.APP_OAUTH2_USER_ID,
            APP_WEBAUTHN_USER.APP_WEBAUTHN_USER_ID,
            WEBAUTHN_CREDENTIAL.APP_WEBAUTHN_USER_ID);

    @Test
    void everyColumnThatHoldsAUserEitherKeepsTheAccountOrIsRemovedWithIt() {
        List<TableField<?, ?>> blocking = AccountReferences.blocking();

        List<String> unhandled = DefaultSchema.DEFAULT_SCHEMA.getTables().stream()
                .flatMap(table -> Arrays.stream(table.fields()))
                .map(field -> (TableField<?, ?>) field)
                .filter(field -> USER_COLUMN.matcher(field.getName().toLowerCase(Locale.ROOT)).matches())
                // IDs are numbers; a column of text such as `installed_by` is not one.
                .filter(field -> Number.class.isAssignableFrom(field.getType()))
                .filter(field -> !OTHER_IDS.contains(field) && !blocking.contains(field)
                        && !AccountReferences.REMOVED_WITH_THE_ACCOUNT.contains(field))
                .map(Object::toString)
                .toList();

        assertThat(unhandled).isEmpty();
        assertThat(blocking).contains(BUSINESS_TERM.CREATED_BY, MESSAGE.SENDER_ID, EXCEPTION.CREATED_BY,
                ABIE.CREATED_BY, TOP_LEVEL_ASBIEP.OWNER_USER_ID);
    }

    @Test
    void asksForTheReferencesWithoutAForeignKeyToo() {
        List<String> statements = new ArrayList<>();

        try {
            repositoryOn(statements).hasData(new UserId(BigInteger.TEN));
        } catch (NullPointerException ignored) {
            // the mocked connection gives no answer: the statement that is issued is under test
        }

        assertThat(statements).singleElement().asString()
                .contains("business_term.created_by = ?", "release_package_load_job.owner_user_id = ?")
                .doesNotContain("user_tenant", "message.recipient_id");
    }

    @Test
    void removesTheTenantMembershipsWithTheAccount() {
        List<String> statements = new ArrayList<>();
        DSLContext dslContext = recording(statements);

        new JooqAccountCommandRepository(dslContext, null, mock(RepositoryFactory.class), null)
                .delete(new UserId(BigInteger.TEN));

        assertThat(statements).anySatisfy(statement -> assertThat(statement).startsWith("delete from").contains("user_tenant"));
    }

    private static JooqAccountQueryRepository repositoryOn(List<String> statements) {
        return new JooqAccountQueryRepository(recording(statements), null, mock(RepositoryFactory.class));
    }

    private static DSLContext recording(List<String> statements) {
        return DSL.using(new MockConnection(context -> {
            statements.add(context.sql().toLowerCase(Locale.ROOT).replace("`", "").replace("oagi.", ""));
            return new MockResult[]{new MockResult(0, DSL.using(SQLDialect.MYSQL).newResult(APP_USER.APP_USER_ID))};
        }), SQLDialect.MYSQL);
    }
}
