package org.oagi.score.gateway.http.api.bie_management.service;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.repository.BiePackageQueryRepository;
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
 * The rules of the transfer of a BIE Package, which the transfer and the request to take it over both go through: only a BIE Package in
 * the 'WIP' state, only by its owner, not to the one who owns it already, and an administrator can in any state.
 */
class BiePackageOwnershipTransferRulesTest {

    private final RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
    private final BiePackageCommandService biePackageService = new BiePackageCommandService();

    private final ScoreUser owner = user(1, "owner", ScoreRole.END_USER);
    private final ScoreUser asker = user(2, "asker", ScoreRole.END_USER);
    private final ScoreUser administrator = user(4, "admin", ScoreRole.END_USER, ScoreRole.ADMINISTRATOR);

    BiePackageOwnershipTransferRulesTest() {
        ReflectionTestUtils.setField(biePackageService, "repositoryFactory", repositoryFactory);
    }

    private static ScoreUser user(long id, String loginId, ScoreRole... roles) {
        return new ScoreUser(new UserId(BigInteger.valueOf(id)), loginId, loginId, loginId + "@example.com", true, List.of(roles));
    }

    private static UserSummaryRecord summary(ScoreUser user) {
        return new UserSummaryRecord(user.userId(), user.username(), "x", List.of(ScoreRole.END_USER));
    }

    private BiePackageSummaryRecord biePackage(BieState state, ScoreUser ownerOfThePackage) {
        BiePackageSummaryRecord biePackage = mock(BiePackageSummaryRecord.class);
        when(biePackage.biePackageId()).thenReturn(new BiePackageId(BigInteger.valueOf(5)));
        when(biePackage.state()).thenReturn(state);
        when(biePackage.owner()).thenReturn(summary(ownerOfThePackage));
        return biePackage;
    }

    @Test
    void aBiePackageInTheWipStateCanBeTransferred() {
        assertThatCode(() -> biePackageService.assertOwnershipTransferable(owner, asker, biePackage(BieState.WIP, owner)))
                .doesNotThrowAnyException();
    }

    @Test
    void aBiePackageIsCheckedAsTheTransferChecksIt() {
        assertThatThrownBy(() -> biePackageService.assertOwnershipTransferable(owner, asker, biePackage(BieState.QA, owner)))
                .hasMessage("Only the BIE package in 'WIP' state can be modified.");
        assertThatThrownBy(() -> biePackageService.assertOwnershipTransferable(
                user(3, "other", ScoreRole.END_USER), asker, biePackage(BieState.WIP, owner)))
                .hasMessage("It only allows to modify the BIE package by the owner.");
        assertThatThrownBy(() -> biePackageService.assertOwnershipTransferable(owner, owner, biePackage(BieState.WIP, owner)))
                .hasMessage("You already own this BIE package.");
        assertThatCode(() -> biePackageService.assertOwnershipTransferable(administrator, asker, biePackage(BieState.Production, owner)))
                .as("an administrator transfers in any state").doesNotThrowAnyException();
    }

    @Test
    void theTransferOfABiePackageGivesTheSameMessagesForTheSameRules() {
        BiePackageQueryRepository packageQuery = mock(BiePackageQueryRepository.class);
        when(repositoryFactory.biePackageQueryRepository(any())).thenReturn(packageQuery);
        BiePackageId id = new BiePackageId(BigInteger.valueOf(5));
        BiePackageSummaryRecord inQa = biePackage(BieState.QA, owner);
        when(packageQuery.getBiePackageSummary(id)).thenReturn(inQa);

        assertThatThrownBy(() -> biePackageService.transferOwnership(owner, id, asker))
                .hasMessage("Only the BIE package in 'WIP' state can be modified.");
        assertThatThrownBy(() -> biePackageService.transferOwnership(owner, id, owner))
                .as("the state is checked first").hasMessage("Only the BIE package in 'WIP' state can be modified.");
    }
}
