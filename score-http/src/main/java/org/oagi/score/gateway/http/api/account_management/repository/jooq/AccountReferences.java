package org.oagi.score.gateway.http.api.account_management.repository.jooq;

import org.jooq.ForeignKey;
import org.jooq.TableField;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.oagi.score.gateway.http.common.repository.jooq.entity.Keys.KEY_APP_USER_PRIMARY;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.*;

/**
 * The columns that hold the ID of a user, as far as the removal of an account is concerned.
 */
public final class AccountReferences {

    /** Rows that only configure the account, or were sent to it: they are removed with the account. */
    static final Set<TableField<?, ?>> REMOVED_WITH_THE_ACCOUNT = Set.of(
            APP_OAUTH2_USER.APP_USER_ID,
            APP_WEBAUTHN_USER.APP_USER_ID,
            MESSAGE.RECIPIENT_ID,
            USER_TENANT.APP_USER_ID);

    /** The columns that refer to a user without a foreign key: the database would let the user go and leave them dangling. */
    public static final List<TableField<?, ?>> WITHOUT_FOREIGN_KEY = List.of(
            BUSINESS_TERM.CREATED_BY, BUSINESS_TERM.LAST_UPDATED_BY,
            ASBIE_BIZTERM.CREATED_BY, ASBIE_BIZTERM.LAST_UPDATED_BY,
            BBIE_BIZTERM.CREATED_BY, BBIE_BIZTERM.LAST_UPDATED_BY,
            ASCC_BIZTERM.CREATED_BY, ASCC_BIZTERM.LAST_UPDATED_BY,
            BCC_BIZTERM.CREATED_BY, BCC_BIZTERM.LAST_UPDATED_BY,
            BIE_PACKAGE_TOP_LEVEL_ASBIEP.CREATED_BY,
            OAS_RESOURCE_TAG.CREATED_BY, OAS_RESOURCE_TAG.LAST_UPDATED_BY,
            RELEASE_PACKAGE_LOAD_JOB.OWNER_USER_ID);

    private AccountReferences() {
    }

    /** The columns whose rows keep an account from being removed: authorship, updates, ownership and sent messages. */
    static List<TableField<?, ?>> blocking() {
        return Stream.concat(
                        KEY_APP_USER_PRIMARY.getReferences().stream()
                                .<TableField<?, ?>>map(foreignKey -> (TableField<?, ?>) ((ForeignKey<?, ?>) foreignKey).getFields().get(0)),
                        WITHOUT_FOREIGN_KEY.stream())
                .filter(column -> !REMOVED_WITH_THE_ACCOUNT.contains(column))
                .collect(Collectors.toList());
    }
}
