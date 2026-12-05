package org.oagi.score.gateway.http.api.mail.service;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.api.mail.controller.payload.SendMailRequest;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * A notification of something that is already done must not fail the request that did it.
 */
class MailServiceNotificationTest {

    private final ScoreUser requester = new ScoreUser(null, "u", "U", null, false, List.of());

    private MailService mailService() {
        return mailService("smtp.example.com");
    }

    private MailService mailService(String smtpHost) {
        ApplicationConfigurationQueryService configuration = mock(ApplicationConfigurationQueryService.class);
        when(configuration.getProperty(any(), eq("score.mail.smtp.host"))).thenReturn(smtpHost);
        MailService mailService = spy(new MailService());
        ReflectionTestUtils.setField(mailService, "applicationConfigurationService", configuration);
        return mailService;
    }

    @Test
    void skipsTheMailWithoutTouchingTheSuppliedRequestWhenNoSmtpHostIsConfigured() {
        for (String smtpHost : new String[]{null, "", "  "}) {
            MailService mailService = mailService(smtpHost);

            Optional<String> warning = mailService.sendNotification(requester, () -> {
                throw new AssertionError("The mail must not be built.");
            });

            assertEquals(Optional.empty(), warning);
            verify(mailService, never()).sendMail(any(), any());
        }
    }

    @Test
    void returnsNothingWhenTheMailIsSent() {
        MailService mailService = mailService();
        doNothing().when(mailService).sendMail(any(), any());

        assertEquals(Optional.empty(), mailService.sendNotification(requester, SendMailRequest::new));

        verify(mailService).sendMail(eq(requester), any());
    }

    @Test
    void returnsTheReasonInsteadOfThrowingWhenTheMailCannotBeSent() {
        MailService mailService = mailService();
        doThrow(new IllegalStateException("The user 'u' does not have a registered email address."))
                .when(mailService).sendMail(any(), any());

        Optional<String> warning = assertDoesNotThrow(() -> mailService.sendNotification(requester, SendMailRequest::new));

        assertEquals(Optional.of("The user 'u' does not have a registered email address."), warning);
    }

    @Test
    void returnsTheReasonWhenTheMailCannotBeBuilt() {
        MailService mailService = mailService();

        Optional<String> warning = mailService.sendNotification(requester, () -> {
            throw new IllegalArgumentException("Not found a target user.");
        });

        assertEquals(Optional.of("Not found a target user."), warning);
        verify(mailService, never()).sendMail(any(), any());
    }

    @Test
    void namesTheExceptionWhenItHasNoMessage() {
        MailService mailService = mailService();
        doThrow(new NullPointerException()).when(mailService).sendMail(any(), any());

        assertEquals(Optional.of("NullPointerException"), mailService.sendNotification(requester, SendMailRequest::new));
    }
}
