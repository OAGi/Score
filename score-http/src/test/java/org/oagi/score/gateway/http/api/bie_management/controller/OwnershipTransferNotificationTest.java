package org.oagi.score.gateway.http.api.bie_management.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.bie_management.controller.payload.BiePackageTransferOwnershipRequest;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.library_management.model.LibrarySummaryRecord;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.service.BiePackageQueryService;
import org.oagi.score.gateway.http.api.mail.controller.payload.SendMailRequest;
import org.oagi.score.gateway.http.api.bie_management.service.BieService;
import org.oagi.score.gateway.http.api.bie_management.service.BiePackageCommandService;
import org.oagi.score.gateway.http.api.mail.service.MailService;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * The ownership has been transferred before the notification is sent, so a notification that fails is a warning
 * next to the success and not a failure of the request.
 */
class OwnershipTransferNotificationTest {

    private final ScoreUser requester = new ScoreUser(null, "owner", "Owner", null, false, List.of());
    private final ScoreUser target = new ScoreUser(null, "target", "Target", "t@example.com", true, List.of());
    private final AuthenticatedPrincipal principal = () -> "owner";

    private BieService bieService;
    private BiePackageCommandService biePackageCommandService;
    private BiePackageQueryService biePackageQueryService;
    private SessionService sessionService;
    private MailService mailService;

    @BeforeEach
    void setUp() {
        bieService = mock(BieService.class);
        biePackageCommandService = mock(BiePackageCommandService.class);
        biePackageQueryService = mock(BiePackageQueryService.class);
        sessionService = mock(SessionService.class);
        mailService = mock(MailService.class);
        when(sessionService.asScoreUser(any(AuthenticatedPrincipal.class))).thenReturn(requester);
        when(sessionService.getScoreUserByUsername("target")).thenReturn(target);
        when(biePackageCommandService.transferOwnership(any(), any(), any())).thenReturn(true);
    }

    private BieListController bieListController() {
        BieListController controller = new BieListController();
        ReflectionTestUtils.setField(controller, "bieService", bieService);
        ReflectionTestUtils.setField(controller, "sessionService", sessionService);
        ReflectionTestUtils.setField(controller, "mailService", mailService);
        return controller;
    }

    private BiePackageCommandController biePackageController() {
        BiePackageCommandController controller = new BiePackageCommandController();
        ReflectionTestUtils.setField(controller, "biePackageCommandService", biePackageCommandService);
        ReflectionTestUtils.setField(controller, "biePackageQueryService", biePackageQueryService);
        ReflectionTestUtils.setField(controller, "sessionService", sessionService);
        ReflectionTestUtils.setField(controller, "mailService", mailService);
        return controller;
    }

    private ResponseEntity<?> transferBie(Boolean sendNotification) {
        return bieListController().transferOwnership(principal, new TopLevelAsbiepId(BigInteger.TEN), sendNotification,
                Map.of("targetLoginId", "target"));
    }

    private ResponseEntity<?> transferPackage(Boolean sendNotification) {
        return biePackageController().transferOwnership(principal, new BiePackageId(BigInteger.TEN),
                new BiePackageTransferOwnershipRequest(null, "target", sendNotification));
    }

    @Test
    void bieTransferSucceedsWithoutBodyWhenTheNotificationIsSent() {
        when(mailService.sendNotification(any(), any())).thenReturn(Optional.empty());

        ResponseEntity<?> response = transferBie(true);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        assertNull(response.getBody());
        verify(bieService).transferOwnership(requester, new TopLevelAsbiepId(BigInteger.TEN), "target");
    }

    @Test
    void bieTransferSucceedsWithAWarningWhenTheNotificationFails() {
        when(mailService.sendNotification(any(), any()))
                .thenReturn(Optional.of("The user 'owner' does not have a registered email address."));

        ResponseEntity<?> response = transferBie(true);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(Map.of("notificationWarning", "The user 'owner' does not have a registered email address."),
                response.getBody());
        verify(bieService).transferOwnership(requester, new TopLevelAsbiepId(BigInteger.TEN), "target");
    }

    @Test
    void bieTransferSendsNoNotificationWhenNoneIsAsked() {
        ResponseEntity<?> response = transferBie(false);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verifyNoInteractions(mailService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void bieNotificationIsBuiltFromTheBieOfTheServerForTheTarget() {
        when(mailService.sendNotification(any(), any())).thenReturn(Optional.empty());
        TopLevelAsbiepId id = new TopLevelAsbiepId(BigInteger.TEN);
        TopLevelAsbiepSummaryRecord bie = mock(TopLevelAsbiepSummaryRecord.class);
        when(bie.den()).thenReturn("Order. Details");
        when(bie.library()).thenReturn(new LibrarySummaryRecord(null, "OAGIS", "Published", false, false));
        when(bie.release()).thenReturn(new ReleaseSummaryRecord(null, null, "10.12", null));
        when(bieService.getTopLevelAsbiepSummary(requester, id)).thenReturn(bie);
        SendMailRequest mail = new SendMailRequest();
        when(mailService.bieOwnershipTransferAcceptance(target, bie)).thenReturn(mail);

        transferBie(true);

        var captor = org.mockito.ArgumentCaptor.forClass(Supplier.class);
        verify(mailService).sendNotification(eq(requester), captor.capture());
        assertSame(mail, captor.getValue().get());
    }

    @Test
    @SuppressWarnings("unchecked")
    void biePackageNotificationIsBuiltFromThePackageOfTheServerForTheTarget() {
        when(mailService.sendNotification(any(), any())).thenReturn(Optional.empty());
        BiePackageId id = new BiePackageId(BigInteger.TEN);
        BiePackageSummaryRecord biePackage = mock(BiePackageSummaryRecord.class);
        when(biePackage.name()).thenReturn("Package");
        when(biePackage.versionName()).thenReturn("v1");
        when(biePackage.versionId()).thenReturn("2");
        when(biePackageQueryService.getBiePackageSummary(requester, id)).thenReturn(biePackage);
        SendMailRequest mail = new SendMailRequest();
        when(mailService.biePackageOwnershipTransferAcceptance(target, id, "Package", "v1", "2")).thenReturn(mail);

        transferPackage(true);

        var captor = org.mockito.ArgumentCaptor.forClass(Supplier.class);
        verify(mailService).sendNotification(eq(requester), captor.capture());
        assertSame(mail, captor.getValue().get());
    }

    @Test
    void biePackageTransferSucceedsWithAWarningWhenTheNotificationFails() {
        when(mailService.sendNotification(any(), any())).thenReturn(Optional.of("SMTP is down"));

        ResponseEntity<Map<String, String>> response = biePackageController().transferOwnership(principal,
                new BiePackageId(BigInteger.TEN), new BiePackageTransferOwnershipRequest(null, "target", true));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(Map.of("notificationWarning", "SMTP is down"), response.getBody());
    }

    @Test
    void biePackageTransferSucceedsWithoutBodyWhenTheNotificationIsSentOrNotAsked() {
        when(mailService.sendNotification(any(), any())).thenReturn(Optional.empty());

        assertNull(transferPackage(true).getBody());
        assertNull(transferPackage(null).getBody());
        verify(mailService, times(1)).sendNotification(any(), any());
    }
}
