package org.oagi.score.gateway.http.api.mail.service;

import jakarta.mail.*;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.internet.PreencodedMimeBodyPart;
import org.apache.commons.text.StringEscapeUtils;
import org.apache.commons.text.StringSubstitutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.jooq.DSLContext;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.api.mail.controller.payload.SendMailRequest;
import org.oagi.score.gateway.http.configuration.WebBaseUrl;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.model.base.ScoreDataAccessException;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.TextTemplateRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Supplier;

import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.TEXT_TEMPLATE;

@Service
@Transactional(readOnly = true)
public class MailService {

    @Autowired
    private ApplicationConfigurationQueryService applicationConfigurationService;

    @Autowired
    private DSLContext dslContext;

    @Value("${score.web-base-url:}")
    private String webBaseUrl;

    /** What the web application's address falls back to, when only the GitHub integration has one. */
    @Value("${score.integration.github.web-base-url:}")
    private String githubWebBaseUrl;

    private static final Logger logger = LoggerFactory.getLogger(MailService.class);

    private static final String MISSING_WEB_BASE_URL_WARNING = "SCORE_WEB_BASE_URL (score.web-base-url) is not set, "
            + "so the e-mails that hold a link to this installation (e-mail verification, BIE and BIE Package ownership "
            + "transfers) are not sent. Set it to the address users open the web application at.";

    /** Tells the administrator at startup, because nothing else shows it until a recipient finds a broken link. */
    @EventListener(ApplicationReadyEvent.class)
    void warnWhenWebBaseUrlIsNotSet() {
        if (!WebBaseUrl.isConfigured(webBaseUrl, githubWebBaseUrl)) {
            logger.warn(MISSING_WEB_BASE_URL_WARNING);
        }
    }

    private Session createSession(ScoreUser requester) {
        Properties props = new Properties();

        boolean smtpAuth = applicationConfigurationService.getBooleanProperty(
                requester, "score.mail.smtp.auth", true);
        boolean smtpSslEnable = applicationConfigurationService.getBooleanProperty(
                requester, "score.mail.smtp.ssl.enable", false);
        boolean smtpStartTlsEnable = applicationConfigurationService.getBooleanProperty(
                requester, "score.mail.smtp.starttls.enable", true);
        String smtpHost = applicationConfigurationService.getProperty(requester, "score.mail.smtp.host");
        int smtpPort = applicationConfigurationService.getIntProperty(
                requester, "score.mail.smtp.port", (smtpStartTlsEnable) ? 587 : ((smtpSslEnable) ? 465 : 25));

        props.put("mail.smtp.host", smtpHost);
        props.put("mail.smtp.port", smtpPort);
        props.put("mail.smtp.auth", smtpAuth);
        props.put("mail.smtp.ssl.enable", smtpSslEnable);
        props.put("mail.smtp.starttls.enable", smtpStartTlsEnable);

        String authenticationMethod = applicationConfigurationService.getProperty(
                requester, "score.mail.smtp.auth.method");
        if ("Password".equals(authenticationMethod)) {
            String smtpUserName = applicationConfigurationService.getProperty(
                    requester, "score.mail.smtp.auth.username");
            String smtpUserPassword = applicationConfigurationService.getProperty(
                    requester, "score.mail.smtp.auth.password");

            return Session.getInstance(props, new Authenticator() {
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(smtpUserName, smtpUserPassword);
                }
            });
        } else {
            throw new IllegalStateException("Unsupported Mail Authentication Method: " + authenticationMethod);
        }
    }

    /**
     * Sends a notification of something that has already been done, as a best effort. Nothing is sent when no SMTP
     * host is configured, since a deployment without a mail server is a normal one. A failure (a missing e-mail
     * address, an unreachable mail server) is logged and returned instead of thrown, so that it does not make the
     * request that did the work fail.
     *
     * @return the reason why the notification was not sent, or empty when it was sent or when no SMTP host is configured
     */
    public Optional<String> sendNotification(ScoreUser requester, Supplier<SendMailRequest> request) {
        String smtpHost = applicationConfigurationService.getProperty(requester, "score.mail.smtp.host");
        if (smtpHost == null || smtpHost.isBlank()) {
            logger.debug("The notification e-mail was skipped: no SMTP host is configured.");
            return Optional.empty();
        }
        try {
            sendMail(requester, request.get());
            return Optional.empty();
        } catch (RuntimeException e) {
            logger.warn("The notification e-mail was not sent: {}", e.getMessage(), e);
            return Optional.of(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    void sendMail(ScoreUser requester, SendMailRequest request) {
        Session session = createSession(requester);

        String senderAddress = requester.emailAddress();
        if (senderAddress == null) {
            throw new IllegalStateException("The user '" + requester.username() + "' does not have a registered email address.");
        }
        MimeMessage msg = new MimeMessage(session);
        try {
            msg.setFrom(new InternetAddress(senderAddress, requester.name(), "UTF-8"));
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new IllegalStateException("Invalid sender address: " + senderAddress, e);
        }

        ScoreUser recipient = request.getRecipient();
        if (recipient == null) {
            throw new IllegalArgumentException("Not found a recipient.");
        }
        String recipientEmail = recipient.emailAddress();
        if (recipientEmail == null) {
            throw new IllegalStateException("The user '" + recipient.username() + "' does not have a registered email address.");
        }
        try {
            msg.setRecipients(Message.RecipientType.TO,
                    new Address[]{
                            new InternetAddress(recipientEmail, recipient.name(), "UTF-8")
                    });
        } catch (MessagingException | UnsupportedEncodingException | NullPointerException e) {
            throw new IllegalArgumentException("Invalid recipient address: " + recipientEmail, e);
        }
        try {
            Map<String, Object> parameters = new HashMap<>(request.getParameters());
            parameters.put("sender", requester.username());
            parameters.put("senderName", requester.name());
            parameters.put("senderEmail", requester.emailAddress());
            parameters.put("recipient", recipient.username());
            parameters.put("recipientName", recipient.name());
            parameters.put("recipientEmail", recipient.emailAddress());
            setSubjectAndContent(msg, request.getTemplateName(), parameters);
        } catch (MessagingException e) {
            throw new IllegalArgumentException("Invalid content: " + e.getMessage(), e);
        }
        try {
            msg.setSentDate(new Date());
        } catch (MessagingException e) {
            throw new IllegalStateException("Unexpected error during mail message creation for the following reason: " + e.getMessage(), e);
        }
        try {
            Transport.send(msg);
        } catch (MessagingException e) {
            throw new IllegalStateException("The email cannot be sent for the following reason: " + e.getMessage(), e);
        }
    }

    /**
     * Fills the placeholders of a template. A value is HTML-escaped in an HTML template, so that a name that holds markup
     * is shown as the text it is, and a placeholder inside a value is left as it is.
     */
    static String render(String template, Map<String, Object> parameters, boolean html) {
        Map<String, String> values = new HashMap<>();
        parameters.forEach((key, value) -> {
            String text = (value == null) ? "" : value.toString();
            values.put(key, html ? StringEscapeUtils.escapeHtml4(text) : text);
        });
        StringSubstitutor sub = new StringSubstitutor(values);
        sub.setDisableSubstitutionInValues(true);
        return sub.replace(template);
    }

    /** The address of a page of the web application; a mail that holds it is not sent when the address is not set. */
    String webLink(String path) {
        if (!WebBaseUrl.isConfigured(webBaseUrl, githubWebBaseUrl)) {
            throw new IllegalStateException("The e-mail was not sent: the address of the web application is not set. "
                    + "An administrator has to set SCORE_WEB_BASE_URL.");
        }
        return WebBaseUrl.resolve(webBaseUrl, githubWebBaseUrl) + path;
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** Sends a test mail to the user who asked for it. */
    public void sendTestMail(ScoreUser requester) {
        send(requester, requester, "test", new HashMap<>());
    }

    /** Asks the owner of a BIE to transfer it to the requester. The recipient and the links are the server's, not the caller's. */
    public void sendBieOwnershipTransferRequest(ScoreUser requester, ScoreUser owner,
                                                TopLevelAsbiepId topLevelAsbiepId, String bieName) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("bie_link", webLink("/profile_bie/" + topLevelAsbiepId.value()));
        parameters.put("bie_name", bieName);
        parameters.put("topLevelAsbiepId", topLevelAsbiepId.value());
        parameters.put("targetLoginId", urlEncode(requester.username()));
        send(requester, owner, "bie-ownership-transfer-request", parameters);
    }

    /**
     * The mail that tells the new owner of a BIE that it was transferred to them, to be sent with
     * {@link #sendNotification}. The link and the name are the server's.
     */
    public SendMailRequest bieOwnershipTransferAcceptance(ScoreUser newOwner,
                                                          TopLevelAsbiepId topLevelAsbiepId, String bieName) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("bie_link", webLink("/profile_bie/" + topLevelAsbiepId.value()));
        parameters.put("bie_name", bieName);
        return mail(newOwner, "bie-ownership-transfer-acceptance", parameters);
    }

    /** Like {@link #bieOwnershipTransferAcceptance}, for a BIE Package. */
    public SendMailRequest biePackageOwnershipTransferAcceptance(ScoreUser newOwner, BiePackageId biePackageId,
                                                                 String versionName, String versionId) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("bie_package_link", webLink("/bie_package/" + biePackageId.value()));
        parameters.put("bie_package_version_name", versionName);
        parameters.put("bie_package_version_id", versionId);
        return mail(newOwner, "bie-package-ownership-transfer-acceptance", parameters);
    }

    /** Sends the link that verifies the e-mail address of the requester; the token is the one the server issued. */
    public void sendEmailValidation(ScoreUser requester, String token) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("email_validation_link", webLink("/settings/email_validation?q=" + urlEncode(token)));
        send(requester, requester, "email-validation", parameters);
    }

    private void send(ScoreUser requester, ScoreUser recipient, String templateName, Map<String, Object> parameters) {
        sendMail(requester, mail(recipient, templateName, parameters));
    }

    private static SendMailRequest mail(ScoreUser recipient, String templateName, Map<String, Object> parameters) {
        SendMailRequest request = new SendMailRequest();
        request.setTemplateName(templateName);
        request.setRecipient(recipient);
        request.setParameters(parameters);
        return request;
    }

    private void setSubjectAndContent(MimeMessage message, String templateName, Map<String, Object> parameters) throws MessagingException {
        TextTemplateRecord textTemplateRecord = dslContext.selectFrom(TEXT_TEMPLATE)
                .where(TEXT_TEMPLATE.NAME.eq(templateName))
                .fetchOptional().orElse(null);

        if (textTemplateRecord == null) {
            throw new ScoreDataAccessException("No template name: " + templateName);
        }

        message.setSubject(textTemplateRecord.getSubject());

        String contentType = textTemplateRecord.getContentType();
        String subtype = contentType.substring(contentType.indexOf("/") + 1);

        PreencodedMimeBodyPart bodyPart = new PreencodedMimeBodyPart("base64");
        bodyPart.setText(render(textTemplateRecord.getTemplate(), parameters, "html".equalsIgnoreCase(subtype)),
                "utf-8", subtype);
        MimeMultipart multipart = new MimeMultipart();
        multipart.addBodyPart(bodyPart);
        message.setContent(multipart);
        message.saveChanges();
    }

}
