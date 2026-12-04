package org.oagi.score.gateway.http.api.bie_management.service;

import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockDataProvider;
import org.jooq.tools.jdbc.MockExecuteContext;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.repository.TopLevelAsbiepQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The rule of the transfer of a BIE: only a BIE in the 'WIP' state, an administrator in any state. The transfer and the request to take
 * over a BIE both go through it, and the transfer keeps its other checks (and their messages) in the order they had.
 */
class BieOwnershipTransferRulesTest {

    private static final TopLevelAsbiepId BIE_ID = new TopLevelAsbiepId(BigInteger.valueOf(7));

    private final List<String> statements = new ArrayList<>();
    private boolean theUserOwnsTheBie = true;

    private final RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
    private final TopLevelAsbiepQueryRepository bieQuery = mock(TopLevelAsbiepQueryRepository.class);
    private final BieService service = new BieService();

    private final ScoreUser owner = user(1, "owner", ScoreRole.END_USER);
    private final ScoreUser administrator = user(4, "admin", ScoreRole.END_USER, ScoreRole.ADMINISTRATOR);

    BieOwnershipTransferRulesTest() {
        MockDataProvider provider = (MockExecuteContext ctx) -> {
            String sql = ctx.sql().toLowerCase(Locale.ROOT);
            statements.add(sql);
            if (sql.startsWith("update")) {
                return new MockResult[]{new MockResult(1, DSL.using(SQLDialect.MARIADB).newResult())};
            }
            var column = DSL.field("c", Long.class);
            var result = DSL.using(SQLDialect.MARIADB).newResult(column);
            if (sql.contains("count(")) {
                result.add(DSL.using(SQLDialect.MARIADB).newRecord(column).values(theUserOwnsTheBie ? 1L : 0L));
            } else {
                result.add(DSL.using(SQLDialect.MARIADB).newRecord(column).values(1L));
            }
            return new MockResult[]{new MockResult(result.size(), result)};
        };
        ReflectionTestUtils.setField(service, "dslContext", DSL.using(new MockConnection(provider), SQLDialect.MARIADB));
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        when(repositoryFactory.topLevelAsbiepQueryRepository(any())).thenReturn(bieQuery);
    }

    private static ScoreUser user(long id, String loginId, ScoreRole... roles) {
        return new ScoreUser(new UserId(BigInteger.valueOf(id)), loginId, loginId, loginId + "@example.com", true, List.of(roles));
    }

    private TopLevelAsbiepSummaryRecord theBieIsIn(BieState state) {
        TopLevelAsbiepSummaryRecord bie = mock(TopLevelAsbiepSummaryRecord.class);
        when(bie.state()).thenReturn(state);
        when(bieQuery.getTopLevelAsbiepSummary(BIE_ID)).thenReturn(bie);
        return bie;
    }

    private boolean updated() {
        return statements.stream().anyMatch(sql -> sql.startsWith("update"));
    }

    // ---- the transfer

    @Test
    void theOwnerTransfersABieInTheWipStateAsBefore() {
        theBieIsIn(BieState.WIP);

        service.transferOwnership(owner, BIE_ID, "target");

        assertThat(updated()).isTrue();
    }

    @Test
    void theOwnerCannotTransferABieThatIsNotInTheWipStateAndNothingIsChanged() {
        for (BieState state : List.of(BieState.QA, BieState.Production)) {
            theBieIsIn(state);

            assertThatThrownBy(() -> service.transferOwnership(owner, BIE_ID, "target"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Only the BIE in 'WIP' state can be modified.");
        }
        assertThat(updated()).isFalse();
    }

    @Test
    void anAdministratorTransfersABieInAnyStateAsBefore() {
        theBieIsIn(BieState.Production);

        service.transferOwnership(administrator, BIE_ID, "target");

        assertThat(updated()).isTrue();
    }

    @Test
    void whatWasRefusedBeforeIsRefusedWithTheSameMessageBeforeTheStateIsLookedAt() {
        theBieIsIn(BieState.Production);
        theUserOwnsTheBie = false;

        assertThatThrownBy(() -> service.transferOwnership(owner, BIE_ID, "target"))
                .hasMessage("This BIE is not owned by the current user.");

        verify(bieQuery, never()).getTopLevelAsbiepSummary(any());
        assertThat(updated()).isFalse();
    }

    // ---- the request to take a BIE over

    @Test
    void theRequestAsksTheSameRule() {
        assertThatCode(() -> service.assertOwnershipTransferable(owner, summaryIn(BieState.WIP))).doesNotThrowAnyException();
        assertThatThrownBy(() -> service.assertOwnershipTransferable(owner, summaryIn(BieState.QA)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Only the BIE in 'WIP' state can be modified.");
        assertThatCode(() -> service.assertOwnershipTransferable(administrator, summaryIn(BieState.Production)))
                .as("an administrator transfers in any state").doesNotThrowAnyException();
    }

    private static TopLevelAsbiepSummaryRecord summaryIn(BieState state) {
        TopLevelAsbiepSummaryRecord bie = mock(TopLevelAsbiepSummaryRecord.class);
        when(bie.state()).thenReturn(state);
        return bie;
    }
}
