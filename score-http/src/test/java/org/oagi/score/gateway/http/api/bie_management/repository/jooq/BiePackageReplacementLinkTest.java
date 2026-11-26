package org.oagi.score.gateway.http.api.bie_management.repository.jooq;

import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Which BIEs a package shows after BIEs are added and replaced. The two statements that the repository issues are applied to
 * the rows of one package held in memory; a package shows each BIE that no row of it says it replaced.
 */
class BiePackageReplacementLinkTest {

    private static final long A = 1, B = 2, C = 3, X = 4, Y = 5;

    /** BIE -> the BIE that it replaced. */
    private final Map<Long, Long> rows = new LinkedHashMap<>();
    private final JooqBiePackageCommandRepository repository = repository();

    private JooqBiePackageCommandRepository repository() {
        ScoreUser requester = mock(ScoreUser.class);
        when(requester.userId()).thenReturn(new UserId(BigInteger.ONE));
        return new JooqBiePackageCommandRepository(DSL.using(new MockConnection(context -> {
            String sql = context.sql().toLowerCase(Locale.ROOT);
            Object[] bindings = context.bindings();
            if (sql.startsWith("update")) {
                long replaced = number(bindings[bindings.length - 1]);
                rows.replaceAll((bie, prev) -> Objects.equals(prev, replaced) ? null : prev);
            } else {
                String columns = sql.substring(0, sql.indexOf(" values"));
                long bie = number(bindings[1]);
                if (columns.contains("prev_top_level_asbiep_id")) {
                    rows.put(bie, number(bindings[2]));
                } else if (!rows.containsKey(bie)) {
                    rows.put(bie, null);
                }
            }
            return new MockResult[]{new MockResult(1, null)};
        }), SQLDialect.MYSQL), requester, mock(RepositoryFactory.class));
    }

    private static long number(Object binding) {
        return ((Number) binding).longValue();
    }

    private static TopLevelAsbiepId id(long value) {
        return new TopLevelAsbiepId(BigInteger.valueOf(value));
    }

    private void add(long bie) {
        repository.addBieToBiePackage(new BiePackageId(BigInteger.TEN), List.of(id(bie)));
    }

    private void replace(long replaced, long replacement) {
        repository.replaceBieInBiePackage(new BiePackageId(BigInteger.TEN), id(replaced), id(replacement));
    }

    private List<Long> shown() {
        return rows.keySet().stream().filter(bie -> !rows.containsValue(bie)).toList();
    }

    @Test
    void addingAReplacedBieBackShowsItAndItsReplacement() {
        add(A);
        replace(A, B);

        add(A);

        assertThat(shown()).containsExactly(A, B);
    }

    @Test
    void addingTheStartOfAChainBackLeavesTheMiddleHidden() {
        add(A);
        replace(A, B);
        replace(B, C);

        add(A);

        assertThat(shown()).containsExactly(A, C);
    }

    @Test
    void replacingABieWithAHiddenOneShowsThatOneAndItsReplacement() {
        add(A);
        replace(A, B);
        add(X);

        replace(X, A);

        assertThat(shown()).containsExactly(A, B);
    }

    /** The recorded behaviour: the replacement overwrites what the BIE had replaced, which is shown again. */
    @Test
    void replacingWithABieThatHadReplacedAnotherShowsThatOtherOneAgain() {
        add(A);
        replace(A, B);
        add(Y);

        replace(Y, B);

        assertThat(shown()).containsExactly(A, B);
    }
}
