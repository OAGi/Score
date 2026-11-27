package org.oagi.score.gateway.http.api.mail.controller;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.service.BieService;
import org.oagi.score.gateway.http.api.mail.controller.payload.BieOwnershipTransferRequestMail;
import org.oagi.score.gateway.http.api.mail.service.MailService;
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
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
    private final BieService bieService = mock(BieService.class);
    private final SessionService sessionService = mock(SessionService.class);
    private final AuthenticatedPrincipal principal = mock(AuthenticatedPrincipal.class);
    private final MailController controller = new MailController();

    private ScoreUser asker = user(ASKER_ID, "asker", ScoreRole.END_USER);
    private final ScoreUser owner = user(OWNER_ID, "owner", ScoreRole.END_USER);

    MailControllerTest() {
        ReflectionTestUtils.setField(controller, "mailService", mailService);
        ReflectionTestUtils.setField(controller, "bieService", bieService);
        ReflectionTestUtils.setField(controller, "sessionService", sessionService);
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
        when(bie.owner()).thenReturn(new UserSummaryRecord(ownerId, "owner", "Owner", List.of(ScoreRole.END_USER)));
        when(bieService.getTopLevelAsbiepSummary(asker, BIE_ID)).thenReturn(bie);
        return bie;
    }

    @Test
    void theOwnerOfTheBieGetsTheRequestWithTheNameOfTheBieFromTheServer() {
        bieOwnedBy(OWNER_ID);

        ResponseEntity<Void> response = controller.requestBieOwnershipTransfer(
                principal, new BieOwnershipTransferRequestMail(BIE_ID));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        verify(mailService).sendBieOwnershipTransferRequest(asker, owner, BIE_ID, "Order. Details");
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

        verify(mailService, never()).sendBieOwnershipTransferRequest(any(), any(), any(), any());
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
}
