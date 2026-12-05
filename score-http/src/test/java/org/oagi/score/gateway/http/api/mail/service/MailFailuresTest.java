package org.oagi.score.gateway.http.api.mail.service;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLHandshakeException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

import static org.assertj.core.api.Assertions.assertThat;

/** What a user is told when a mail cannot be sent: plain words, no mail server, and what to do. */
class MailFailuresTest {

    private static final String CONNECT_TIMEOUT = "Couldn't connect to host, port: smtp.gmail.com, 587; timeout 10000";

    private static MessagingException connectFailure(Throwable cause) {
        return new MessagingException(CONNECT_TIMEOUT, (Exception) cause);
    }

    @Test
    void aMailServerThatCannotBeReachedIsToldInPlainWordsWithoutTheNameOfTheServer() {
        for (Throwable cause : new Throwable[]{new SocketTimeoutException("Connect timed out"), new ConnectException("Connection refused"),
                new UnknownHostException("smtp.gmail.com"), new NoRouteToHostException("No route to host")}) {
            String message = MailFailures.sendFailure(connectFailure(cause), false);

            assertThat(message).startsWith("The mail server cannot be reached.").contains("ask an administrator");
            assertThat(message).doesNotContain("smtp.gmail.com").doesNotContain("587").doesNotContain("timeout 10000")
                    .doesNotContain("Couldn't connect");
        }
    }

    @Test
    void aMailServerThatDoesNotAnswerInTimeIsToldSo() {
        String message = MailFailures.sendFailure(new MessagingException("x", new SocketTimeoutException("Read timed out")), false);

        assertThat(message).startsWith("The mail server did not answer in time.");
    }

    @Test
    void aMailAccountThatIsNotAcceptedIsLeftToAnAdministrator() {
        String message = MailFailures.sendFailure(new AuthenticationFailedException("535 5.7.8 Username and Password not accepted"), false);

        assertThat(message).contains("did not accept the mail account").contains("An administrator has to check")
                .doesNotContain("535").doesNotContain("Username and Password");
    }

    @Test
    void aSecureConnectionThatCannotBeMadeIsToldSo() {
        String message = MailFailures.sendFailure(new MessagingException("x", new SSLHandshakeException("PKIX path building failed")), false);

        assertThat(message).startsWith("A secure connection to the mail server could not be made.").doesNotContain("PKIX");
    }

    @Test
    void aMessageThatTheServerRefusedIsToldSo() {
        String message = MailFailures.sendFailure(new SendFailedException("Invalid Addresses"), false);

        assertThat(message).startsWith("The mail server refused the message");
    }

    @Test
    void anyOtherFailureIsToldWithoutItsReason() {
        String message = MailFailures.sendFailure(new MessagingException("550 internal relay at 10.0.0.7 failed"), false);

        assertThat(message).startsWith("The mail server could not send the message.").doesNotContain("10.0.0.7");
    }

    @Test
    void anAdministratorGetsTheReasonOfTheLibraryToFindOutWhatIsWrong() {
        String message = MailFailures.sendFailure(connectFailure(new SocketTimeoutException("Connect timed out")), true);

        assertThat(message).startsWith("The mail server cannot be reached.").endsWith("Detail: " + CONNECT_TIMEOUT);
    }

    @Test
    void anAdministratorGetsOnlyTheFirstLineOfAReasonThatHasMore() {
        String message = MailFailures.sendFailure(new MessagingException("first line\nsecond line"), true);

        assertThat(message).endsWith("Detail: first line").doesNotContain("second line");
    }

    @Test
    void aFailureWithoutAReasonHasNoEmptyDetail() {
        assertThat(MailFailures.sendFailure(new MessagingException(), true)).doesNotContain("Detail");
    }

    @Test
    void aCauseThatPointsAtItselfDoesNotLoopForever() {
        MessagingException e = new MessagingException("x") {
            @Override
            public synchronized Throwable getCause() {
                return this;
            }
        };

        assertThat(MailFailures.sendFailure(e, false)).startsWith("The mail server could not send the message.");
    }

    @Test
    void aProviderThatDoesNotGiveTheAccessIsToldInPlainWords() {
        IllegalStateException cause = new IllegalStateException("The OAuth2 token endpoint cannot be reached: I/O error on POST request "
                + "for \"https://oauth2.example.com/token\": Connect timed out");

        String user = MailFailures.accessFailure(cause, false);
        String administrator = MailFailures.accessFailure(cause, true);

        assertThat(user).startsWith("The sign-in service of the mail provider did not give the access").doesNotContain("example.com");
        assertThat(administrator).startsWith(user).contains("Detail: The OAuth2 token endpoint cannot be reached");
    }
}
