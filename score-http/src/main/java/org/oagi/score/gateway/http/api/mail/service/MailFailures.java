package org.oagi.score.gateway.http.api.mail.service;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;

import javax.net.ssl.SSLException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/**
 * What a user is told when a mail cannot be sent. The reason of the mail library ("Couldn't connect to host, port: smtp.example.com,
 * 587; timeout 10000") names the mail server, which a user has no use for and should not learn; a user is told what went wrong in
 * plain words and who can fix it. An administrator, who has to find out what is wrong with the mail settings, also gets the reason
 * of the library. The reason is in the log either way, as the cause of the exception.
 */
final class MailFailures {

    private static final String ASK_ADMIN = "Try again later; if it keeps failing, ask an administrator to check the mail settings.";

    private MailFailures() {
    }

    /** What a user is told of a mail that the mail server did not take. */
    static String sendFailure(MessagingException e, boolean administrator) {
        String friendly;
        if (e instanceof AuthenticationFailedException) {
            friendly = "The mail server did not accept the mail account that the application signs in with. "
                    + "An administrator has to check the account and the password in the mail settings.";
        } else if (hasCause(e, SSLException.class)) {
            friendly = "A secure connection to the mail server could not be made. "
                    + "An administrator has to check the encryption settings of the mail server.";
        } else if (isConnectFailure(e)) {
            friendly = "The mail server cannot be reached. " + ASK_ADMIN;
        } else if (hasCause(e, SocketTimeoutException.class)) {
            friendly = "The mail server did not answer in time. " + ASK_ADMIN;
        } else if (e instanceof SendFailedException) {
            friendly = "The mail server refused the message, for example because it did not accept the address of the sender "
                    + "or of the recipient.";
        } else {
            friendly = "The mail server could not send the message. " + ASK_ADMIN;
        }
        return withDetail(friendly, e.getMessage(), administrator);
    }

    /** What a user is told when the mail provider does not give the access that the mail needs (OAuth2). */
    static String accessFailure(IllegalStateException e, boolean administrator) {
        return withDetail("The sign-in service of the mail provider did not give the access that the mail needs. "
                + "Try again later; if it keeps failing, ask an administrator to check the OAuth2 settings of the mail.",
                e.getMessage(), administrator);
    }

    /** The friendly text, and for an administrator the reason as the library or the provider gave it. */
    private static String withDetail(String friendly, String detail, boolean administrator) {
        if (!administrator || detail == null || detail.isBlank()) {
            return friendly;
        }
        String firstLine = detail.strip().lines().findFirst().orElse("");
        return friendly + " Detail: " + firstLine;
    }

    /** The mail server was not reached: refused, not found, no route, or no connection in the time given. */
    private static boolean isConnectFailure(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t.getClass().getSimpleName().equals("MailConnectException")
                    || t instanceof ConnectException || t instanceof UnknownHostException || t instanceof NoRouteToHostException) {
                return true;
            }
            if (t instanceof SocketTimeoutException && t.getMessage() != null
                    && t.getMessage().toLowerCase().contains("connect")) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasCause(Throwable e, Class<? extends Throwable> type) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
