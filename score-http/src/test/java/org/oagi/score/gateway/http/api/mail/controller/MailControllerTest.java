package org.oagi.score.gateway.http.api.mail.controller;

import org.oagi.score.gateway.http.api.mail.controller.payload.OwnershipTransferRequestSubject;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.library_management.model.LibrarySummaryRecord;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.service.BieService;
import org.oagi.score.gateway.http.api.bie_management.service.BiePackageCommandService;
import org.oagi.score.gateway.http.api.bie_management.service.BiePackageQueryService;
import org.oagi.score.gateway.http.api.cc_management.model.CcOwnershipSubject;
import org.oagi.score.gateway.http.api.cc_management.service.CcCommandService;
import org.oagi.score.gateway.http.api.cc_management.service.CcQueryService;
import org.oagi.score.gateway.http.api.mail.controller.payload.BiePackageOwnershipTransferRequestMail;
import org.oagi.score.gateway.http.api.mail.controller.payload.CcOwnershipTransferRequestMail;
import org.oagi.score.gateway.http.api.mail.controller.payload.BieOwnershipTransferRequestMail;
import org.oagi.score.gateway.http.api.mail.controller.payload.OwnershipTransferRequestDetail;
import org.oagi.score.gateway.http.api.mail.service.MailService;
import org.oagi.score.gateway.http.api.mail.service.OwnershipTransferRequestStore;
import org.oagi.score.gateway.http.api.mail.service.OwnershipTransferRequestStore.Request;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.math.BigInteger;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MailControllerTest {

    private static final UserId ASKER_ID = new UserId(BigInteger.ONE);
    private static final UserId OWNER_ID = new UserId(BigInteger.TWO);
    private static final TopLevelAsbiepId BIE_ID = new TopLevelAsbiepId(BigInteger.valueOf(7));

    private final MailService mailService = mock(MailService.class);
    private final org.oagi.score.gateway.http.api.message_management.service.MessageCommandService messageCommandService = mock(org.oagi.score.gateway.http.api.message_management.service.MessageCommandService.class);
    private final BieService bieService = mock(BieService.class);
    private final BiePackageQueryService biePackageQueryService = mock(BiePackageQueryService.class);
    private final CcQueryService ccQueryService = mock(CcQueryService.class);
    private final SessionService sessionService = mock(SessionService.class);
    private final BiePackageCommandService biePackageCommandService = mock(BiePackageCommandService.class);
    private final CcCommandService ccCommandService = mock(CcCommandService.class);
    private final OwnershipTransferRequestStore transferRequests = mock(OwnershipTransferRequestStore.class);
    private final AuthenticatedPrincipal principal = mock(AuthenticatedPrincipal.class);
    private final MailController controller = new MailController();

    private ScoreUser asker = user(ASKER_ID, "asker", ScoreRole.END_USER);
    private final ScoreUser owner = user(OWNER_ID, "owner", ScoreRole.END_USER);

    MailControllerTest() {
        ReflectionTestUtils.setField(controller, "mailService", mailService);
        ReflectionTestUtils.setField(controller, "messageCommandService", messageCommandService);
        ReflectionTestUtils.setField(controller, "bieService", bieService);
        ReflectionTestUtils.setField(controller, "biePackageQueryService", biePackageQueryService);
        ReflectionTestUtils.setField(controller, "ccQueryService", ccQueryService);
        ReflectionTestUtils.setField(controller, "sessionService", sessionService);
        ReflectionTestUtils.setField(controller, "biePackageCommandService", biePackageCommandService);
        ReflectionTestUtils.setField(controller, "ccCommandService", ccCommandService);
        ReflectionTestUtils.setField(controller, "transferRequests", transferRequests);
        when(transferRequests.issue(any())).thenReturn("tok");
        when(transferRequests.validity()).thenReturn(Duration.ofDays(3));
        when(sessionService.asScoreUser(principal)).thenAnswer(invocation -> asker);
        when(sessionService.getScoreUserByUserId(OWNER_ID)).thenReturn(owner);
    }

    private static ScoreUser user(UserId userId, String username, ScoreRole role) {
        return new ScoreUser(userId, username, username, username + "@example.com", true, List.of(role));
    }

    private TopLevelAsbiepSummaryRecord bieOwnedBy(UserId ownerId) {
        TopLevelAsbiepSummaryRecord bie = mock(TopLevelAsbiepSummaryRecord.class);
        when(bie.topLevelAsbiepId()).thenReturn(BIE_ID);
        when(bie.den()).thenReturn("Order. Details");
        when(bie.state()).thenReturn(BieState.WIP);
        when(bie.library()).thenReturn(new LibrarySummaryRecord(null, "OAGIS", "Published", false, false));
        when(bie.release()).thenReturn(new ReleaseSummaryRecord(null, null, "10.12", null));
        when(bie.owner()).thenReturn(new UserSummaryRecord(ownerId, "owner", "Owner", List.of(ScoreRole.END_USER)));
        when(bieService.getTopLevelAsbiepSummary(asker, BIE_ID)).thenReturn(bie);
        return bie;
    }

    @Test
    void theOwnerOfTheBieGetsTheRequestWithTheNameOfTheBieFromTheServer() {
        TopLevelAsbiepSummaryRecord bie = bieOwnedBy(OWNER_ID);

        ResponseEntity<Void> response = controller.requestBieOwnershipTransfer(
                principal, new BieOwnershipTransferRequestMail(BIE_ID));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        verify(mailService).sendOwnershipTransferRequest(asker, owner, OwnershipTransferRequestSubject.ofBie(bie), "tok", Duration.ofDays(3));
        verify(messageCommandService).sendOwnershipTransferRequest(asker, owner, OwnershipTransferRequestSubject.ofBie(bie), "tok", Duration.ofDays(3));
        verify(transferRequests).issue(new Request("BIE", BIE_ID.value(), ASKER_ID, OWNER_ID));
    }

    @Test
    void aBieThatDoesNotExistIsRefusedAndNothingIsSent() {
        when(bieService.getTopLevelAsbiepSummary(asker, BIE_ID)).thenThrow(new IllegalArgumentException("Not found a BIE."));

        assertThatThrownBy(() -> controller.requestBieOwnershipTransfer(
                principal, new BieOwnershipTransferRequestMail(BIE_ID)))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(mailService);
    }

    @Test
    void anOwnerWhoCannotBeFoundIsRefusedWithAClearErrorAndNothingIsSent() {
        bieOwnedBy(new UserId(BigInteger.TEN));

        assertThatThrownBy(() -> controller.requestBieOwnershipTransfer(
                principal, new BieOwnershipTransferRequestMail(BIE_ID)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Not found an owner of the BIE.");

        verifyNoInteractions(mailService);
    }

    @Test
    void theOwnerCannotAskForTheirOwnBie() {
        asker = owner;
        bieOwnedBy(OWNER_ID);

        assertThatThrownBy(() -> controller.requestBieOwnershipTransfer(
                principal, new BieOwnershipTransferRequestMail(BIE_ID)))
                .isInstanceOf(IllegalArgumentException.class);

        verify(mailService, never()).sendOwnershipTransferRequest(any(), any(), any(), any(), any());
    }

    @Test
    void theOwnerOfTheBiePackageGetsTheRequestWithTheNameOfThePackageFromTheServer() {
        BiePackageId id = new BiePackageId(BigInteger.valueOf(5));
        BiePackageSummaryRecord biePackage = mock(BiePackageSummaryRecord.class);
        when(biePackage.biePackageId()).thenReturn(id);
        when(biePackage.state()).thenReturn(BieState.WIP);
        when(biePackage.owner()).thenReturn(new UserSummaryRecord(OWNER_ID, "owner", "Owner", List.of(ScoreRole.END_USER)));
        when(biePackageQueryService.getBiePackageSummary(asker, id)).thenReturn(biePackage);

        ResponseEntity<Void> response = controller.requestBiePackageOwnershipTransfer(
                principal, new BiePackageOwnershipTransferRequestMail(id));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        verify(mailService).sendOwnershipTransferRequest(asker, owner, OwnershipTransferRequestSubject.ofBiePackage(biePackage), "tok", Duration.ofDays(3));
        verify(messageCommandService).sendOwnershipTransferRequest(asker, owner, OwnershipTransferRequestSubject.ofBiePackage(biePackage), "tok", Duration.ofDays(3));
    }

    @Test
    void aBiePackageThatDoesNotExistIsRefusedAndNothingIsSent() {
        BiePackageId id = new BiePackageId(BigInteger.valueOf(5));

        assertThatThrownBy(() -> controller.requestBiePackageOwnershipTransfer(
                principal, new BiePackageOwnershipTransferRequestMail(id)))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(mailService);
    }

    @Test
    void theOwnerCannotAskForTheirOwnBiePackage() {
        asker = owner;
        BiePackageId id = new BiePackageId(BigInteger.valueOf(5));
        BiePackageSummaryRecord biePackage = mock(BiePackageSummaryRecord.class);
        when(biePackage.owner()).thenReturn(new UserSummaryRecord(OWNER_ID, "owner", "Owner", List.of(ScoreRole.END_USER)));
        when(biePackageQueryService.getBiePackageSummary(asker, id)).thenReturn(biePackage);

        assertThatThrownBy(() -> controller.requestBiePackageOwnershipTransfer(
                principal, new BiePackageOwnershipTransferRequestMail(id)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The BIE Package is already owned by the requester.");

        verifyNoInteractions(mailService);
    }

    @Test
    void theOwnerOfTheCoreComponentGetsTheRequestWithTheNameOfTheComponentFromTheServer() {
        CcOwnershipSubject cc = new CcOwnershipSubject("ACC", BigInteger.valueOf(9), "Party. Details", null, null,
                new UserSummaryRecord(OWNER_ID, "owner", "Owner", List.of(ScoreRole.END_USER)), CcState.WIP);
        when(ccQueryService.getOwnershipSubject(asker, "ACC", BigInteger.valueOf(9))).thenReturn(cc);

        ResponseEntity<Void> response = controller.requestCcOwnershipTransfer(
                principal, new CcOwnershipTransferRequestMail("ACC", BigInteger.valueOf(9)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        verify(mailService).sendOwnershipTransferRequest(asker, owner, OwnershipTransferRequestSubject.ofCoreComponent(cc), "tok", Duration.ofDays(3));
        verify(messageCommandService).sendOwnershipTransferRequest(asker, owner, OwnershipTransferRequestSubject.ofCoreComponent(cc), "tok", Duration.ofDays(3));
        verify(transferRequests).issue(new Request("ACC", BigInteger.valueOf(9), ASKER_ID, OWNER_ID));
    }

    @Test
    void theOwnerCannotAskForTheirOwnCoreComponent() {
        asker = owner;
        CcOwnershipSubject cc = new CcOwnershipSubject("DT", BigInteger.valueOf(9), "Code. Type", null, null,
                new UserSummaryRecord(OWNER_ID, "owner", "Owner", List.of(ScoreRole.END_USER)), CcState.WIP);
        when(ccQueryService.getOwnershipSubject(asker, "DT", BigInteger.valueOf(9))).thenReturn(cc);

        assertThatThrownBy(() -> controller.requestCcOwnershipTransfer(
                principal, new CcOwnershipTransferRequestMail("DT", BigInteger.valueOf(9))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The core component is already owned by the requester.");

        verifyNoInteractions(mailService);
    }

    @Test
    void anAdministratorSendsTheTestMailToThemselves() {
        asker = user(ASKER_ID, "admin", ScoreRole.ADMINISTRATOR);

        ResponseEntity<Void> response = controller.sendTestMail(principal);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        verify(mailService).sendTestMail(asker);
    }

    @Test
    void aUserWhoIsNotAnAdministratorCannotSendTheTestMail() {
        assertThatThrownBy(() -> controller.sendTestMail(principal)).isInstanceOf(AccessControlException.class);

        verifyNoInteractions(mailService);
    }

    /** No endpoint takes a template name, so that the application cannot be made to send a message of a caller's making. */
    @Test
    void noEndpointTakesATemplateNameARecipientOrALinkFromTheCaller() {
        String base = MailController.class.getAnnotation(RequestMapping.class).value()[0];
        for (var method : MailController.class.getDeclaredMethods()) {
            PostMapping mapping = method.getAnnotation(PostMapping.class);
            if (mapping == null) {
                continue;
            }
            assertThat(base + Arrays.toString(mapping.value())).doesNotContain("{");
            for (var parameter : method.getParameters()) {
                assertThat(parameter.getAnnotations())
                        .noneMatch(a -> a.annotationType().getSimpleName().equals("PathVariable")
                                || a.annotationType().getSimpleName().equals("RequestParam"));
            }
        }
    }

    @Test
    void aBieThatTheOwnerCouldNotTransferIsRefusedAndNothingIsSent() {
        TopLevelAsbiepSummaryRecord bie = bieOwnedBy(OWNER_ID);
        doThrow(new IllegalArgumentException("Only the BIE in 'WIP' state can be modified."))
                .when(bieService).assertOwnershipTransferable(owner, bie);

        assertThatThrownBy(() -> controller.requestBieOwnershipTransfer(principal, new BieOwnershipTransferRequestMail(BIE_ID)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Only the BIE in 'WIP' state can be modified.");

        verifyNoInteractions(mailService);
        verify(transferRequests, never()).issue(any());
    }

    @Test
    void aBiePackageThatTheOwnerCouldNotTransferToTheRequesterIsRefusedAndNothingIsSent() {
        BiePackageId id = new BiePackageId(BigInteger.valueOf(5));
        BiePackageSummaryRecord biePackage = mock(BiePackageSummaryRecord.class);
        when(biePackage.biePackageId()).thenReturn(id);
        when(biePackage.owner()).thenReturn(new UserSummaryRecord(OWNER_ID, "owner", "Owner", List.of(ScoreRole.END_USER)));
        when(biePackageQueryService.getBiePackageSummary(asker, id)).thenReturn(biePackage);
        doThrow(new IllegalArgumentException("The owner can transfer this BIE Package only to a developer, so you cannot ask for it."))
                .when(biePackageCommandService).assertOwnershipTransferable(owner, asker, biePackage);

        assertThatThrownBy(() -> controller.requestBiePackageOwnershipTransfer(
                principal, new BiePackageOwnershipTransferRequestMail(id)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The owner can transfer this BIE Package only to a developer, so you cannot ask for it.");

        verifyNoInteractions(mailService);
        verify(transferRequests, never()).issue(any());
    }

    @Test
    void aCoreComponentThatTheOwnerCouldNotTransferToTheRequesterIsRefusedAndNothingIsSent() {
        CcOwnershipSubject cc = new CcOwnershipSubject("ACC", BigInteger.valueOf(9), "Party. Details", null, null,
                new UserSummaryRecord(OWNER_ID, "owner", "Owner", List.of(ScoreRole.DEVELOPER)), CcState.Published);
        when(ccQueryService.getOwnershipSubject(asker, "ACC", BigInteger.valueOf(9))).thenReturn(cc);
        doThrow(new IllegalArgumentException("The ACC 'Party. Details' cannot be transferred because it is in the 'Published' state. "
                + "Only ACCs in the 'WIP' state can be transferred."))
                .when(ccCommandService).assertOwnershipTransferable(owner, cc);

        assertThatThrownBy(() -> controller.requestCcOwnershipTransfer(
                principal, new CcOwnershipTransferRequestMail("ACC", BigInteger.valueOf(9))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Only ACCs in the 'WIP' state can be transferred.");

        verifyNoInteractions(mailService);
        verify(transferRequests, never()).issue(any());
    }

    @Test
    void theRulesOfTheTransferAreAskedOfTheServiceOfTheItem() {
        BiePackageId id = new BiePackageId(BigInteger.valueOf(5));
        BiePackageSummaryRecord biePackage = mock(BiePackageSummaryRecord.class);
        when(biePackage.biePackageId()).thenReturn(id);
        when(biePackage.owner()).thenReturn(new UserSummaryRecord(OWNER_ID, "owner", "Owner", List.of(ScoreRole.END_USER)));
        when(biePackageQueryService.getBiePackageSummary(asker, id)).thenReturn(biePackage);
        CcOwnershipSubject cc = new CcOwnershipSubject("ACC", BigInteger.valueOf(9), "Party. Details", null, null,
                new UserSummaryRecord(OWNER_ID, "owner", "Owner", List.of(ScoreRole.END_USER)), CcState.WIP);
        when(ccQueryService.getOwnershipSubject(asker, "ACC", BigInteger.valueOf(9))).thenReturn(cc);

        TopLevelAsbiepSummaryRecord bie = bieOwnedBy(OWNER_ID);

        controller.requestBieOwnershipTransfer(principal, new BieOwnershipTransferRequestMail(BIE_ID));
        controller.requestBiePackageOwnershipTransfer(principal, new BiePackageOwnershipTransferRequestMail(id));
        controller.requestCcOwnershipTransfer(principal, new CcOwnershipTransferRequestMail("ACC", BigInteger.valueOf(9)));

        verify(bieService).assertOwnershipTransferable(owner, bie);
        verify(biePackageCommandService).assertOwnershipTransferable(owner, asker, biePackage);
        verify(ccCommandService).assertOwnershipTransferable(owner, cc);
    }

    private void theBieIsOwnedByTheOwner() {
        TopLevelAsbiepSummaryRecord bie = mock(TopLevelAsbiepSummaryRecord.class);
        when(bie.owner()).thenReturn(new UserSummaryRecord(OWNER_ID, "owner", "Owner", List.of(ScoreRole.END_USER)));
        when(bieService.getTopLevelAsbiepSummary(any(), any())).thenReturn(bie);
    }

    private void theRequestOfTheAsker() {
        when(transferRequests.find("tok")).thenReturn(Optional.of(new Request("BIE", BIE_ID.value(), ASKER_ID, OWNER_ID)));
        when(sessionService.getScoreUserByUserId(ASKER_ID)).thenReturn(user(ASKER_ID, "asker", ScoreRole.END_USER));
    }

    @Test
    void theOwnerSeesTheRequestAsTheServerStoredIt() {
        theRequestOfTheAsker();
        theBieIsOwnedByTheOwner();
        asker = owner;

        OwnershipTransferRequestDetail detail = controller.getOwnershipTransferRequest(principal, "tok");

        assertThat(detail).isEqualTo(new OwnershipTransferRequestDetail("PENDING", "BIE", BIE_ID.value(), "asker", "owner"));
    }

    @Test
    void aTokenThatIsNotKnownIsNoRequest() {
        when(transferRequests.find("forged")).thenReturn(Optional.empty());
        asker = owner;

        assertThatThrownBy(() -> controller.getOwnershipTransferRequest(principal, "forged"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aUserWhoIsNeitherTheOwnerNorAnAdministratorCannotSeeTheRequest() {
        theRequestOfTheAsker();
        theBieIsOwnedByTheOwner();
        asker = user(new UserId(BigInteger.TEN), "other", ScoreRole.END_USER);

        assertThatThrownBy(() -> controller.getOwnershipTransferRequest(principal, "tok"))
                .isInstanceOf(AccessControlException.class);
    }

    @Test
    void anAdministratorSeesTheRequest() {
        theRequestOfTheAsker();
        theBieIsOwnedByTheOwner();
        asker = user(new UserId(BigInteger.TEN), "admin", ScoreRole.ADMINISTRATOR);

        assertThat(controller.getOwnershipTransferRequest(principal, "tok").requesterLoginId()).isEqualTo("asker");
    }

    @Test
    void theOwnerIsToldWhenTheSubjectHasAnotherOwnerNow() {
        theRequestOfTheAsker();
        TopLevelAsbiepSummaryRecord bie = mock(TopLevelAsbiepSummaryRecord.class);
        when(bie.owner()).thenReturn(new UserSummaryRecord(new UserId(BigInteger.TEN), "x", "X", List.of(ScoreRole.END_USER)));
        when(bieService.getTopLevelAsbiepSummary(any(), any())).thenReturn(bie);
        asker = owner;

        assertThat(controller.getOwnershipTransferRequest(principal, "tok").status()).isEqualTo("OWNER_CHANGED");
    }

    @Test
    void theOwnerIsToldWhenTheRequestWasAnswered() {
        when(transferRequests.findAnswered("tok")).thenReturn(Optional.of(new Request("BIE", BIE_ID.value(), ASKER_ID, OWNER_ID)));
        when(sessionService.getScoreUserByUserId(ASKER_ID)).thenReturn(user(ASKER_ID, "asker", ScoreRole.END_USER));
        asker = owner;

        OwnershipTransferRequestDetail detail = controller.getOwnershipTransferRequest(principal, "tok");

        assertThat(detail.status()).isEqualTo("ANSWERED");
        verifyNoInteractions(bieService);
    }

    @Test
    void aUserWhoIsNotTheOwnerIsNotToldThatTheRequestWasAnswered() {
        when(transferRequests.findAnswered("tok")).thenReturn(Optional.of(new Request("BIE", BIE_ID.value(), ASKER_ID, OWNER_ID)));
        asker = user(new UserId(BigInteger.TEN), "other", ScoreRole.END_USER);

        assertThatThrownBy(() -> controller.getOwnershipTransferRequest(principal, "tok"))
                .isInstanceOf(AccessControlException.class);
    }

    @Test
    void onlyTheOwnerOrAnAdministratorEndsTheRequest() {
        theRequestOfTheAsker();
        asker = user(new UserId(BigInteger.TEN), "other", ScoreRole.END_USER);
        assertThatThrownBy(() -> controller.endOwnershipTransferRequest(principal, "tok"))
                .isInstanceOf(AccessControlException.class);
        verify(transferRequests, never()).markAnswered(any());

        asker = owner;
        controller.endOwnershipTransferRequest(principal, "tok");
        verify(transferRequests).markAnswered("tok");
    }

}
