package org.oagi.score.gateway.http.api.cc_management.controller;

import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.CcTransferOwnershipRequest;
import org.oagi.score.gateway.http.api.cc_management.model.CcOwnershipSubject;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.cc_management.service.CcCommandService;
import org.oagi.score.gateway.http.api.cc_management.service.CcQueryService;
import org.oagi.score.gateway.http.api.mail.controller.payload.SendMailRequest;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The core component has been transferred before the notification is sent, so a notification that fails is a warning
 * next to the success and not a failure of the request.
 */
class CcOwnershipTransferNotificationTest {

    private static final AccManifestId ACC_ID = new AccManifestId(BigInteger.valueOf(9));

    private final ScoreUser requester = new ScoreUser(null, "owner", "Owner", null, false, List.of());
    private final ScoreUser target = new ScoreUser(null, "target", "Target", "t@example.com", true, List.of());
    private final AuthenticatedPrincipal principal = () -> "owner";

    private final CcCommandService ccCommandService = mock(CcCommandService.class);
    private final CcQueryService ccQueryService = mock(CcQueryService.class);
    private final SessionService sessionService = mock(SessionService.class);
    private final MailService mailService = mock(MailService.class);
    private final CcCommandController controller = new CcCommandController();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "ccCommandService", ccCommandService);
        ReflectionTestUtils.setField(controller, "ccQueryService", ccQueryService);
        ReflectionTestUtils.setField(controller, "sessionService", sessionService);
        ReflectionTestUtils.setField(controller, "mailService", mailService);
        when(sessionService.asScoreUser(any(AuthenticatedPrincipal.class))).thenReturn(requester);
        when(sessionService.getScoreUserByUsername("target")).thenReturn(target);
    }

    @Test
    void transferSendsNoNotificationWhenNoneIsAsked() {
        ResponseEntity<Map<String, String>> response =
                controller.transferOwnership(principal, ACC_ID, new CcTransferOwnershipRequest("target"));

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(ccCommandService).transferOwnership(requester, target, ACC_ID);
        verifyNoInteractions(mailService);
    }

    @Test
    void transferSucceedsWithoutBodyWhenTheNotificationIsSent() {
        when(mailService.sendNotification(any(), any())).thenReturn(Optional.empty());

        ResponseEntity<Map<String, String>> response =
                controller.transferOwnership(principal, ACC_ID, new CcTransferOwnershipRequest("target", true));

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        assertNull(response.getBody());
    }

    @Test
    void transferSucceedsWithAWarningWhenTheNotificationFails() {
        when(mailService.sendNotification(any(), any())).thenReturn(Optional.of("SMTP is down"));

        ResponseEntity<Map<String, String>> response = controller.transferOwnership(
                principal, new DtManifestId(BigInteger.valueOf(4)), new CcTransferOwnershipRequest("target", true));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(Map.of("notificationWarning", "SMTP is down"), response.getBody());
    }

    @Test
    @SuppressWarnings("unchecked")
    void notificationIsBuiltFromTheCoreComponentOfTheServerForTheTarget() {
        when(mailService.sendNotification(any(), any())).thenReturn(Optional.empty());
        CcOwnershipSubject cc = new CcOwnershipSubject("ACC", BigInteger.valueOf(9), "Party. Details", null, null, null, CcState.WIP);
        when(ccQueryService.getOwnershipSubject(requester, "ACC", BigInteger.valueOf(9))).thenReturn(cc);
        SendMailRequest mail = new SendMailRequest();
        when(mailService.ccOwnershipTransferAcceptance(target, cc)).thenReturn(mail);

        controller.transferOwnership(principal, ACC_ID, new CcTransferOwnershipRequest("target", true));

        ArgumentCaptor<Supplier<SendMailRequest>> captor = ArgumentCaptor.forClass(Supplier.class);
        verify(mailService).sendNotification(eq(requester), captor.capture());
        assertSame(mail, captor.getValue().get());
    }
}
