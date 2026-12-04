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
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.CcOwnershipSubject;
import org.oagi.score.gateway.http.api.mail.controller.payload.SendMailRequest;
import org.oagi.score.gateway.http.api.mail.model.MailTemplateInfo;
import org.oagi.score.gateway.http.api.mail.model.TextTemplate;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.configuration.WebBaseUrl;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.model.base.ScoreDataAccessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.time.Duration;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Properties;
import java.util.function.Supplier;


@Service
@Transactional(readOnly = true)
public class MailService {

    @Autowired
    private ApplicationConfigurationQueryService applicationConfigurationService;

    @Autowired
    private RepositoryFactory repositoryFactory;

    @Value("${score.web-base-url:}")
    private String webBaseUrl;

    /** What the web application's address falls back to, when only the GitHub integration has one. */
    @Value("${score.integration.github.web-base-url:}")
    private String githubWebBaseUrl;

    private static final Logger logger = LoggerFactory.getLogger(MailService.class);

    /**
     * What the time that a mail tells is read from. Its time zone is the one of the server: the application does not know the time
     * zone of the user who gets the mail, so the time says its zone ({@code Dec 4, 2026, 12:10 PM EST}).
     */
    private Clock clock = Clock.systemDefaultZone();

    private static final DateTimeFormatter UNTIL_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a z", Locale.ENGLISH);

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

    @Autowired
    private SmtpOAuth2TokenClient oauth2TokenClient;

    Session createSession(ScoreUser requester) {
        return createSession(SmtpConfiguration.of(applicationConfigurationService, requester), requester.isAdministrator());
    }

    private Session createSession(SmtpConfiguration smtp, boolean administrator) {
        if (!smtp.hasHost()) {
            throw new IllegalStateException("The mail server is not set up. An administrator has to set it in the Application Settings.");
        }
        Properties props = smtp.toProperties();
        if (!smtp.auth()) {
            return Session.getInstance(props);
        }

        String secret;
        if (smtp.isPassword()) {
            secret = smtp.authPassword();
        } else if (smtp.isOAuth2()) {
            if (smtp.authUsername().isBlank()) {
                throw new IllegalStateException("The mail account (the user name) is required to sign in with OAuth2. "
                        + "An administrator has to set it in the mail settings.");
            }
            try {
                secret = oauth2TokenClient.getAccessToken(smtp.oauth2TokenUrl(), smtp.oauth2ClientId(),
                        smtp.oauth2ClientSecret(), smtp.oauth2RefreshToken(), smtp.oauth2Scope(), smtp.timeouts());
            } catch (IllegalStateException e) {
                throw new IllegalStateException(MailFailures.accessFailure(e, administrator), e);
            }
        } else {
            throw new IllegalStateException("The sign-in method of the mail server ('" + smtp.authMethod() + "') is not supported. "
                    + "An administrator has to choose another one in the mail settings.");
        }

        String username = smtp.authUsername();
        return Session.getInstance(props, new Authenticator() {
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(username, secret);
            }
        });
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
        if (!SmtpConfiguration.isHostConfigured(applicationConfigurationService, requester)) {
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
        SmtpConfiguration smtp = SmtpConfiguration.of(applicationConfigurationService, requester);
        Session session = createSession(smtp, requester.isAdministrator());

        // The mail comes from the address the administrator set, when there is one; the requester then gets the replies.
        boolean fixedFrom = !smtp.fromAddress().isBlank();
        String senderAddress = fixedFrom ? smtp.fromAddress() : requester.emailAddress();
        if (senderAddress == null) {
            throw new IllegalStateException("You have no e-mail address, and the mail is sent from it. "
                    + "Add one in the Personal Info of your account.");
        }
        MimeMessage msg = new MimeMessage(session);
        try {
            msg.setFrom(new InternetAddress(senderAddress, requester.name(), "UTF-8"));
            if (fixedFrom && requester.emailAddress() != null && !requester.emailAddress().isBlank()) {
                msg.setReplyTo(new Address[]{new InternetAddress(requester.emailAddress(), requester.name(), "UTF-8")});
            }
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new IllegalStateException("The sender address '" + senderAddress + "' is not a valid e-mail address. "
                    + (fixedFrom ? "An administrator has to correct the 'From' address in the mail settings."
                    : "Correct it in the Personal Info of your account."), e);
        }

        ScoreUser recipient = request.getRecipient();
        if (recipient == null) {
            throw new IllegalArgumentException("The mail has no recipient.");
        }
        String recipientEmail = recipient.emailAddress();
        if (recipientEmail == null) {
            throw new IllegalStateException("The mail cannot be sent to '" + recipient.username()
                    + "': they have not registered an e-mail address.");
        }
        try {
            msg.setRecipients(Message.RecipientType.TO,
                    new Address[]{
                            new InternetAddress(recipientEmail, recipient.name(), "UTF-8")
                    });
        } catch (MessagingException | UnsupportedEncodingException | NullPointerException e) {
            throw new IllegalArgumentException("The e-mail address '" + recipientEmail + "' of the recipient is not valid.", e);
        }
        try {
            Map<String, Object> parameters = new HashMap<>(request.getParameters());
            parameters.put("sender", userLabel(requester));
            parameters.put("senderLoginId", requester.username());
            parameters.put("senderName", requester.name());
            parameters.put("senderEmail", requester.emailAddress());
            parameters.put("recipient", userLabel(recipient));
            parameters.put("recipientLoginId", recipient.username());
            parameters.put("recipientName", recipient.name());
            parameters.put("recipientEmail", recipient.emailAddress());
            setSubjectAndContent(requester, msg, request.getTemplateName(), parameters);
        } catch (MessagingException e) {
            throw new IllegalArgumentException("The content of the mail is not valid: " + e.getMessage(), e);
        }
        try {
            msg.setSentDate(new Date());
        } catch (MessagingException e) {
            throw new IllegalStateException("The mail could not be prepared: " + e.getMessage(), e);
        }
        try {
            Transport.send(msg);
        } catch (MessagingException e) {
            throw new IllegalStateException(MailFailures.sendFailure(e, requester.isAdministrator()), e);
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
            throw new IllegalStateException("The address of the web application is not set, so the links of the mail cannot be made. "
                    + "An administrator has to set SCORE_WEB_BASE_URL.");
        }
        return WebBaseUrl.resolve(webBaseUrl, githubWebBaseUrl) + path;
    }

    /** The login ID, followed by the first name in parentheses when the user has a name: {@code alice (Alice)}. */
    static String userLabel(ScoreUser user) {
        String name = user.name();
        String firstName = (name == null || name.isBlank()) ? "" : name.trim().split("\\s+")[0];
        return (firstName.isEmpty() || firstName.equals(user.username()))
                ? user.username() : user.username() + " (" + firstName + ")";
    }

    /** A time in the unit that fits it, for a mail: {@code 10 minutes}, {@code 1 hour}, {@code 2 days}. */
    static String describe(Duration duration) {
        long minutes = Math.max(1, duration.toMinutes());
        if (minutes % (24 * 60) == 0) {
            return plural(minutes / (24 * 60), "day");
        }
        if (minutes % 60 == 0) {
            return plural(minutes / 60, "hour");
        }
        return plural(minutes, "minute");
    }

    /**
     * The time at which something that is valid for the time given from now is not valid any more, for a mail: the date, the time and the
     * time zone, as {@code Dec 4, 2026, 12:10 PM EST}.
     */
    static String until(Instant now, Duration validFor, ZoneId zone) {
        return UNTIL_FORMAT.format(now.plus(validFor).atZone(zone));
    }

    private String validUntil(Duration validFor) {
        return until(clock.instant(), validFor, clock.getZone());
    }

    private static String plural(long count, String unit) {
        return count + " " + unit + (count == 1 ? "" : "s");
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** Sends a test mail to the user who asked for it. */
    public void sendTestMail(ScoreUser requester) {
        send(requester, requester, MailTemplateCatalog.TEST, new HashMap<>());
    }

    /**
     * Asks the owner of a BIE to transfer it to the requester. The recipient and the links are the server's, not the caller's.
     * The link carries only the token of the request, which the server issued and keeps; the mail tells how long it is valid.
     */
    public void sendBieOwnershipTransferRequest(ScoreUser requester, ScoreUser owner, TopLevelAsbiepSummaryRecord bie,
                                                String requestToken, Duration validFor) {
        Map<String, Object> parameters = bieParameters(bie);
        parameters.put("requestToken", requestToken);
        parameters.put("requestValidity", describe(validFor));
        parameters.put("requestValidUntil", validUntil(validFor));
        send(requester, owner, MailTemplateCatalog.BIE_OWNERSHIP_TRANSFER_REQUEST, parameters);
    }

    /**
     * The mail that tells the new owner of a BIE that it was transferred to them, to be sent with
     * {@link #sendNotification}. The link and the names are the server's.
     */
    public SendMailRequest bieOwnershipTransferAcceptance(ScoreUser newOwner, TopLevelAsbiepSummaryRecord bie) {
        return mail(newOwner, MailTemplateCatalog.BIE_OWNERSHIP_TRANSFER_ACCEPTANCE, bieParameters(bie));
    }

    /** What the mails about a BIE say of it: the link, the names, the library and the release. */
    private Map<String, Object> bieParameters(TopLevelAsbiepSummaryRecord bie) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("bieLink", webLink("/profile_bie/" + bie.topLevelAsbiepId().value()));
        parameters.put("bieDen", bie.den());
        parameters.put("biePropertyTerm", bie.propertyTerm());
        parameters.put("bieLibraryName", bie.library() == null ? "" : bie.library().name());
        parameters.put("bieReleaseNum", bie.release() == null ? "" : bie.release().releaseNum());
        return parameters;
    }

    /** Like {@link #bieOwnershipTransferAcceptance}, for a BIE Package. */
    public SendMailRequest biePackageOwnershipTransferAcceptance(ScoreUser newOwner, BiePackageId biePackageId,
                                                                 String name, String versionName, String versionId) {
        return mail(newOwner, MailTemplateCatalog.BIE_PACKAGE_OWNERSHIP_TRANSFER_ACCEPTANCE,
                biePackageParameters(biePackageId, name, versionName, versionId));
    }

    private Map<String, Object> biePackageParameters(BiePackageId biePackageId, String name, String versionName,
                                                     String versionId) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("biePackageLink", webLink("/bie_package/" + biePackageId.value()));
        parameters.put("biePackageName", name);
        parameters.put("biePackageVersionName", versionName);
        parameters.put("biePackageVersionId", versionId);
        return parameters;
    }

    /** Asks the owner of a BIE Package to transfer it to the requester. The recipient and the links are the server's. */
    public void sendBiePackageOwnershipTransferRequest(ScoreUser requester, ScoreUser owner,
                                                       BiePackageSummaryRecord biePackage, String requestToken,
                                                       Duration validFor) {
        Map<String, Object> parameters = biePackageParameters(biePackage.biePackageId(), biePackage.name(),
                biePackage.versionName(), biePackage.versionId());
        parameters.put("requestToken", requestToken);
        parameters.put("requestValidity", describe(validFor));
        parameters.put("requestValidUntil", validUntil(validFor));
        send(requester, owner, MailTemplateCatalog.BIE_PACKAGE_OWNERSHIP_TRANSFER_REQUEST, parameters);
    }

    /** What the mails about a core component say of it: the link, the names, the type, the library and the release. */
    private Map<String, Object> ccParameters(CcOwnershipSubject cc) {
        String path = "DT".equals(cc.type())
                ? "/data_type/" + cc.manifestId()
                : "/core_component/" + cc.type().toLowerCase() + "/" + cc.manifestId();
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("ccLink", webLink(path));
        parameters.put("ccDen", cc.den());
        parameters.put("ccLibraryName", cc.library() == null ? "" : cc.library().name());
        parameters.put("ccReleaseNum", cc.release() == null ? "" : cc.release().releaseNum());
        parameters.put("ccType", cc.type());
        return parameters;
    }

    /** Asks the owner of a core component to transfer it to the requester. The recipient and the links are the server's. */
    public void sendCcOwnershipTransferRequest(ScoreUser requester, ScoreUser owner, CcOwnershipSubject cc,
                                               String requestToken, Duration validFor) {
        Map<String, Object> parameters = ccParameters(cc);
        parameters.put("requestToken", requestToken);
        parameters.put("requestValidity", describe(validFor));
        parameters.put("requestValidUntil", validUntil(validFor));
        send(requester, owner, MailTemplateCatalog.CC_OWNERSHIP_TRANSFER_REQUEST, parameters);
    }

    /** Like {@link #bieOwnershipTransferAcceptance}, for a core component. */
    public SendMailRequest ccOwnershipTransferAcceptance(ScoreUser newOwner, CcOwnershipSubject cc) {
        return mail(newOwner, MailTemplateCatalog.CC_OWNERSHIP_TRANSFER_ACCEPTANCE, ccParameters(cc));
    }

    /** Sends the link that verifies the e-mail address of the requester; the token is the one the server issued. */
    public void sendEmailValidation(ScoreUser requester, String token, Duration validFor) {
        sendMail(requester, emailValidation(requester, token, validFor));
    }

    /**
     * The mail with the link that verifies the e-mail address of the user, to be sent with {@link #sendNotification} when a
     * failure must not undo the work that came before it (the change of the address).
     */
    public SendMailRequest emailValidation(ScoreUser requester, String token, Duration validFor) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("emailValidationLink", webLink("/settings/email_validation?q=" + urlEncode(token)));
        parameters.put("emailValidationValidity", describe(validFor));
        parameters.put("emailValidationValidUntil", validUntil(validFor));
        return mail(requester, MailTemplateCatalog.EMAIL_VALIDATION, parameters);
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

    private void setSubjectAndContent(ScoreUser requester, MimeMessage message, String templateName,
                                      Map<String, Object> parameters) throws MessagingException {
        TextTemplate textTemplate = repositoryFactory.textTemplateQueryRepository(requester).findByName(templateName)
                .orElseThrow(() -> new ScoreDataAccessException("No template name: " + templateName));

        message.setSubject(textTemplate.subject());

        String contentType = textTemplate.contentType();
        String subtype = contentType.substring(contentType.indexOf("/") + 1);

        PreencodedMimeBodyPart bodyPart = new PreencodedMimeBodyPart("base64");
        bodyPart.setText(render(textTemplate.template(), parameters, "html".equalsIgnoreCase(subtype)),
                "utf-8", subtype);
        MimeMultipart multipart = new MimeMultipart();
        multipart.addBodyPart(bodyPart);
        message.setContent(multipart);
        message.saveChanges();
    }

    private static final List<String> CONTENT_TYPES = List.of("text/html", "text/plain");
    private static final int MAX_SUBJECT_LENGTH = 200;
    private static final Pattern PLACEHOLDER = Pattern.compile("(?<!\\$)\\$\\{\\s*([^}:\\s]*)");
    private static final Pattern CLOSED_PLACEHOLDER = Pattern.compile("(?<!\\$)\\$\\{[^}$]*}");
    private static final Pattern UNESCAPED_OPENING = Pattern.compile("(?<!\\$)\\$\\{");

    /** The mail templates of the application, for an administrator to edit; one that is not stored yet is empty. */
    public List<MailTemplateInfo> getMailTemplates(ScoreUser requester) {
        requireAdministrator(requester);
        var query = repositoryFactory.textTemplateQueryRepository(requester);
        return MailTemplateCatalog.all().stream().map(definition -> {
            TextTemplate stored = query.findByName(definition.name()).orElse(null);
            return new MailTemplateInfo(definition.name(), definition.title(),
                    stored == null || stored.subject() == null ? "" : stored.subject(),
                    stored == null || stored.contentType() == null ? "text/html" : stored.contentType(),
                    stored == null || stored.template() == null ? "" : stored.template(),
                    definition.placeholders());
        }).toList();
    }

    /** Stores the subject, the content type and the body of a template, when the body only uses placeholders that are filled. */
    @Transactional
    public void updateMailTemplate(ScoreUser requester, String name, String subject, String contentType, String template) {
        requireAdministrator(requester);
        MailTemplateCatalog.Definition definition = definition(name);
        if (subject == null || subject.isBlank() || subject.length() > MAX_SUBJECT_LENGTH) {
            throw new IllegalArgumentException("The subject is required, and at most " + MAX_SUBJECT_LENGTH + " characters.");
        }
        requireContentType(contentType);
        if (template == null || template.isBlank()) {
            throw new IllegalArgumentException("The content is required.");
        }
        // What is left when the placeholders that are closed are taken away must not hold the start of one.
        if (UNESCAPED_OPENING.matcher(CLOSED_PLACEHOLDER.matcher(template).replaceAll("")).find()) {
            throw new IllegalArgumentException("The content has a placeholder that is not closed: add }.");
        }
        Set<String> unknown = new LinkedHashSet<>();
        Matcher matcher = PLACEHOLDER.matcher(template);
        while (matcher.find()) {
            if (!definition.has(matcher.group(1))) {
                unknown.add("${" + matcher.group(1) + "}");
            }
        }
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("The content uses placeholders that this mail does not fill: "
                    + String.join(", ", unknown) + ".");
        }
        repositoryFactory.textTemplateCommandRepository(requester)
                .upsert(new TextTemplate(name, subject.trim(), contentType, template));
    }

    /** The body as the recipient would see it, with the sample values of the placeholders; nothing is stored. */
    public String previewMailTemplate(ScoreUser requester, String name, String contentType, String template) {
        requireAdministrator(requester);
        MailTemplateCatalog.Definition definition = definition(name);
        requireContentType(contentType);
        Map<String, Object> samples = new HashMap<>();
        definition.placeholders().forEach(p -> samples.put(p.name(), p.sample()));
        return render(template == null ? "" : template, samples, "text/html".equals(contentType));
    }

    private static MailTemplateCatalog.Definition definition(String name) {
        return MailTemplateCatalog.find(name)
                .orElseThrow(() -> new IllegalArgumentException("Unknown mail template: " + name));
    }

    private static void requireContentType(String contentType) {
        if (!CONTENT_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("The content type has to be one of " + CONTENT_TYPES + ".");
        }
    }

    private static void requireAdministrator(ScoreUser requester) {
        if (!requester.isAdministrator()) {
            throw new AccessControlException(requester);
        }
    }

}
