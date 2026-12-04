package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.CcOwnershipSubject;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.repository.AccQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The rules of the transfer of a core component are in one place, and the transfer and the request to take over a core component
 * both go through it: only a core component in the 'WIP' state, and only by its owner (or an administrator).
 */
class CcOwnershipTransferRulesTest {

    private final RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
    private final CcCommandService service = new CcCommandService();

    private final ScoreUser owner = user(1, "owner", ScoreRole.END_USER);
    private final ScoreUser asker = user(2, "asker", ScoreRole.END_USER);

    CcOwnershipTransferRulesTest() {
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
    }

    private static ScoreUser user(long id, String loginId, ScoreRole... roles) {
        return new ScoreUser(new UserId(BigInteger.valueOf(id)), loginId, loginId, loginId + "@example.com", true, List.of(roles));
    }

    private CcOwnershipSubject cc(String type, CcState state, ScoreUser ownerOfTheComponent) {
        return new CcOwnershipSubject(type, BigInteger.valueOf(9), "Party. Details", null, null,
                new UserSummaryRecord(ownerOfTheComponent.userId(), ownerOfTheComponent.username(), "x", List.of(ScoreRole.END_USER)), state);
    }

    @Test
    void aCoreComponentInTheWipStateCanBeTransferred() {
        for (String type : List.of("ACC", "ASCCP", "BCCP", "DT")) {
            assertThatCode(() -> service.assertOwnershipTransferable(owner, cc(type, CcState.WIP, owner))).doesNotThrowAnyException();
        }
    }

    @Test
    void aCoreComponentThatIsNotInTheWipStateIsRefusedWithTheMessageOfTheTransfer() {
        for (String type : List.of("ACC", "ASCCP", "BCCP", "DT")) {
            assertThatThrownBy(() -> service.assertOwnershipTransferable(owner, cc(type, CcState.Published, owner)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("The " + type + " 'Party. Details' cannot be transferred because it is in the 'Published' state. "
                            + "Only " + type + "s in the 'WIP' state can be transferred.");
        }
    }

    @Test
    void onlyTheOwnerOrAnAdministratorCanTransferIt() {
        ScoreUser other = user(3, "other", ScoreRole.END_USER);
        ScoreUser administrator = user(4, "admin", ScoreRole.END_USER, ScoreRole.ADMINISTRATOR);

        assertThatThrownBy(() -> service.assertOwnershipTransferable(other, cc("ACC", CcState.WIP, owner)))
                .hasMessage("It only allows to modify the core component by the owner.");
        assertThatCode(() -> service.assertOwnershipTransferable(administrator, cc("ACC", CcState.WIP, owner)))
                .doesNotThrowAnyException();
    }

    @Test
    void theTransferItselfGivesTheSameMessageForTheSameRule() {
        // the transfer calls the same rules: the message of a core component that is not in the 'WIP' state did not change
        AccQueryRepository accQuery = mock(AccQueryRepository.class);
        AccSummaryRecord acc = mock(AccSummaryRecord.class);
        when(repositoryFactory.accQueryRepository(any())).thenReturn(accQuery);
        AccManifestId id = new AccManifestId(BigInteger.valueOf(9));
        when(accQuery.getAccSummary(id)).thenReturn(acc);
        when(acc.den()).thenReturn("Party. Details");
        when(acc.state()).thenReturn(CcState.Draft);
        when(acc.owner()).thenReturn(new UserSummaryRecord(owner.userId(), "owner", "x", List.of(ScoreRole.END_USER)));

        assertThatThrownBy(() -> service.transferOwnership(owner, asker, id))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The ACC 'Party. Details' cannot be transferred because it is in the 'Draft' state. "
                        + "Only ACCs in the 'WIP' state can be transferred.");

        when(acc.state()).thenReturn(CcState.WIP);
        assertThatThrownBy(() -> service.transferOwnership(user(3, "other", ScoreRole.END_USER), asker, id))
                .hasMessage("It only allows to modify the core component by the owner.");
    }
}
