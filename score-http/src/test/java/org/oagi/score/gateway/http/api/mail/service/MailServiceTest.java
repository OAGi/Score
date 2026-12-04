package org.oagi.score.gateway.http.api.mail.service;

import jakarta.mail.MessagingException;
import jakarta.mail.Transport;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.library_management.model.LibrarySummaryRecord;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.api.mail.model.TextTemplate;
import org.oagi.score.gateway.http.api.mail.repository.TextTemplateQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

class MailServiceTest {

    private static final ScoreUser REQUESTER = new ScoreUser(new UserId(BigInteger.ONE), "asker", "Asker",
            "asker@example.com", true, List.of(ScoreRole.END_USER));
    private static final ScoreUser OWNER = new ScoreUser(new UserId(BigInteger.TWO), "owner", "Owner",
            "owner@example.com", true, List.of(ScoreRole.END_USER));

    private static final String HTML = "<p>${recipient} ${sender}</p><a href=\"${bieLink}\">${bieDen}</a>"
            + "<a href=\"${bieLink}/accept?q=${requestToken}\">accept</a>";

    private static TopLevelAsbiepSummaryRecord bie(long id, String den, String propertyTerm, String library, String release) {
        TopLevelAsbiepSummaryRecord bie = mock(TopLevelAsbiepSummaryRecord.class);
        when(bie.topLevelAsbiepId()).thenReturn(new TopLevelAsbiepId(BigInteger.valueOf(id)));
        when(bie.den()).thenReturn(den);
        when(bie.propertyTerm()).thenReturn(propertyTerm);
        when(bie.library()).thenReturn(library == null ? null : new LibrarySummaryRecord(null, library, "Published", false, false));
        when(bie.release()).thenReturn(release == null ? null : new ReleaseSummaryRecord(null, null, release, null));
        return bie;
    }

    private static MailService service(String template, String webBaseUrl, String githubWebBaseUrl) {
        TextTemplateQueryRepository templates = mock(TextTemplateQueryRepository.class);
        when(templates.findByName(any())).thenReturn(Optional.of(new TextTemplate("any", "Subject", "text/html", template)));
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.textTemplateQueryRepository(any())).thenReturn(templates);

        ApplicationConfigurationQueryService configuration = mock(ApplicationConfigurationQueryService.class);
        when(configuration.getProperty(any(), eq("score.mail.smtp.host"))).thenReturn("localhost");
        when(configuration.getProperty(any(), eq("score.mail.smtp.auth.method"))).thenReturn("Password");
        when(configuration.getProperty(any(), eq("score.mail.smtp.auth.username"))).thenReturn("user");
        when(configuration.getProperty(any(), eq("score.mail.smtp.auth.password"))).thenReturn("password");
        when(configuration.getBooleanProperty(any(), anyString(), anyBoolean())).thenReturn(false);
        when(configuration.getIntProperty(any(), anyString(), anyInt())).thenReturn(25);

        MailService service = new MailService();
        ReflectionTestUtils.setField(service, "applicationConfigurationService", configuration);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "webBaseUrl", webBaseUrl);
        ReflectionTestUtils.setField(service, "githubWebBaseUrl", githubWebBaseUrl);
        return service;
    }

    /** What the service hands to the mail transport. */
    private static MimeMessage sent(MockedStatic<Transport> transport) {
        ArgumentCaptor<MimeMessage> message = ArgumentCaptor.forClass(MimeMessage.class);
        transport.verify(() -> Transport.send(message.capture()));
        return message.getValue();
    }

    private static String bodyOf(MimeMessage message) throws Exception {
        return (String) ((MimeMultipart) message.getContent()).getBodyPart(0).getContent();
    }

    @Test
    void anHtmlTemplateShowsMarkupInAValueAsTextAndLeavesAPlaceholderInAValueAlone() {
        String html = MailService.render("<b>${name}</b>", Map.of("name", "<script>alert(1)</script> & \"${sender}\""), true);

        assertThat(html).isEqualTo("<b>&lt;script&gt;alert(1)&lt;/script&gt; &amp; &quot;${sender}&quot;</b>");
    }

    @Test
    void aPlainTextTemplateKeepsTheValueAsItIs() {
        assertThat(MailService.render("${name}", Map.of("name", "<b>x</b> & y"), false)).isEqualTo("<b>x</b> & y");
    }

    @Test
    void aValueWithoutTextIsAnEmptyString() {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("name", null);

        assertThat(MailService.render("[${name}]", parameters, true)).isEqualTo("[]");
    }

    @Test
    void linksAreBuiltFromTheWebApplicationAddressWhicheverOfTheTwoSettingsIsSet() {
        assertThat(service("", "https://score.example.com/", "").webLink("/profile_bie/7"))
                .isEqualTo("https://score.example.com/profile_bie/7");
        assertThat(service("", "", "https://github.example.com").webLink("/profile_bie/7"))
                .isEqualTo("https://github.example.com/profile_bie/7");
        // The application's own setting wins for the mails, the GitHub integration's for GitHub.
        assertThat(service("", "https://score.example.com", "https://github.example.com").webLink("/x"))
                .isEqualTo("https://score.example.com/x");
    }

    @Test
    void aLinkIsRefusedWhenTheAddressOfTheWebApplicationIsNotSet() {
        MailService service = service("${emailValidationLink}", "", " ");
        assertThatThrownBy(() -> service.webLink("/x")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.sendEmailValidation(REQUESTER, "token", Duration.ofMinutes(10))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theRequestForTheTransferOfABieHoldsTheLinksAndTheNameOfTheServer() throws Exception {
        MailService service = service(HTML, "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendBieOwnershipTransferRequest(REQUESTER, OWNER,
                    bie(7, "Order <i>Details</i>", "Order", "OAGIS", "10.12"), "tok-1", Duration.ofDays(3));

            MimeMessage message = sent(transport);
            assertThat(message.getAllRecipients()[0].toString()).contains("owner@example.com");
            assertThat(bodyOf(message))
                    .contains("<a href=\"https://score.example.com/profile_bie/7\">Order &lt;i&gt;Details&lt;/i&gt;</a>")
                    .contains("href=\"https://score.example.com/profile_bie/7/accept?q=tok-1\"")
                    .doesNotContain("<i>");
        }
    }

    @Test
    void theLinkOfTheRequestCarriesOnlyTheTokenAndNoIdOrLoginId() throws Exception {
        MailService service = service(HTML, "https://score.example.com", "");
        ScoreUser asker = new ScoreUser(new UserId(BigInteger.ONE), "a&b=\"c d\"", "Asker",
                "asker@example.com", true, List.of(ScoreRole.END_USER));
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendBieOwnershipTransferRequest(asker, OWNER, bie(7, "Order. Order", "Order", "OAGIS", "10.12"), "tok-1", Duration.ofDays(3));

            assertThat(bodyOf(sent(transport)))
                    .contains("/profile_bie/7/accept?q=tok-1\"")
                    .doesNotContain("targetLoginId")
                    .doesNotContain("topLevelAsbiepId");
        }
    }

    @Test
    void aLoginIdOrANameWithMarkupCannotInjectMarkupIntoTheMail() throws Exception {
        MailService service = service("${sender}|${senderName}|${recipient}", "https://score.example.com", "");
        ScoreUser asker = new ScoreUser(new UserId(BigInteger.ONE), "<script>alert(1)</script>", "\"><img src=x onerror=alert(2)>",
                "asker@example.com", true, List.of(ScoreRole.END_USER));
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendBieOwnershipTransferRequest(asker, OWNER, bie(7, "Order. Order", "Order", "OAGIS", "10.12"), "tok-1", Duration.ofDays(3));

            assertThat(bodyOf(sent(transport))).doesNotContain("<script>").doesNotContain("<img");
        }
    }

    @Test
    void theRequestsTellHowLongTheirLinkIsValid() throws Exception {
        MailService service = service("${requestValidity}", "https://score.example.com", "");
        var acc = new org.oagi.score.gateway.http.api.cc_management.model.CcOwnershipSubject(
                "ACC", BigInteger.valueOf(9), "Party", null, null, null,
                org.oagi.score.gateway.http.api.cc_management.model.CcState.WIP);
        var biePackage = mock(org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageSummaryRecord.class);
        when(biePackage.biePackageId()).thenReturn(new BiePackageId(BigInteger.valueOf(3)));
        for (var validity : Map.of(Duration.ofDays(3), "3 days", Duration.ofDays(1), "1 day", Duration.ofHours(36), "36 hours",
                Duration.ofHours(12), "12 hours", Duration.ofMinutes(90), "90 minutes").entrySet()) {
            try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
                service.sendBieOwnershipTransferRequest(REQUESTER, OWNER, bie(7, "Order. Order", "Order", "OAGIS", "10.12"),
                        "tok", validity.getKey());
                assertThat(bodyOf(sent(transport))).isEqualTo(validity.getValue());
            }
            try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
                service.sendBiePackageOwnershipTransferRequest(REQUESTER, OWNER, biePackage, "tok", validity.getKey());
                assertThat(bodyOf(sent(transport))).isEqualTo(validity.getValue());
            }
            try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
                service.sendCcOwnershipTransferRequest(REQUESTER, OWNER, acc, "tok", validity.getKey());
                assertThat(bodyOf(sent(transport))).isEqualTo(validity.getValue());
            }
        }
    }

    // ---- until when a link is valid: the date, the time and the time zone of the server

    private static final java.time.Instant NOON_IN_NEW_YORK = java.time.Instant.parse("2026-12-04T17:00:00Z");

    private static void theClockIs(MailService service, java.time.Instant now, String zone) {
        ReflectionTestUtils.setField(service, "clock", java.time.Clock.fixed(now, java.time.ZoneId.of(zone)));
    }

    @Test
    void theTimeAtWhichALinkIsNotValidAnyMoreSaysItsDateItsTimeAndItsTimeZone() {
        java.time.ZoneId newYork = java.time.ZoneId.of("America/New_York");

        // 12:00 PM EST now, so a link that is valid for 10 minutes is valid until 12:10 PM EST
        assertThat(MailService.until(NOON_IN_NEW_YORK, Duration.ofMinutes(10), newYork)).isEqualTo("Dec 4, 2026, 12:10 PM EST");
        assertThat(MailService.until(NOON_IN_NEW_YORK, Duration.ofDays(3), newYork)).isEqualTo("Dec 7, 2026, 12:00 PM EST");
        assertThat(MailService.until(NOON_IN_NEW_YORK, Duration.ofHours(36), newYork)).isEqualTo("Dec 6, 2026, 12:00 AM EST");
    }

    @Test
    void theTimeZoneIsTheOneOfTheServerAndItsNameFollowsTheSeason() {
        java.time.Instant summer = java.time.Instant.parse("2026-07-04T16:00:00Z");

        assertThat(MailService.until(summer, Duration.ofMinutes(10), java.time.ZoneId.of("America/New_York")))
                .isEqualTo("Jul 4, 2026, 12:10 PM EDT");
        assertThat(MailService.until(NOON_IN_NEW_YORK, Duration.ofMinutes(10), java.time.ZoneId.of("UTC")))
                .isEqualTo("Dec 4, 2026, 5:10 PM UTC");
        assertThat(MailService.until(NOON_IN_NEW_YORK, Duration.ofMinutes(10), java.time.ZoneId.of("Asia/Seoul")))
                .isEqualTo("Dec 5, 2026, 2:10 AM KST");
    }

    @Test
    void theTimeGoesOverTheEndOfTheDayAndOfTheYear() {
        java.time.Instant lateOnNewYearsEve = java.time.Instant.parse("2026-12-31T23:55:00Z");

        assertThat(MailService.until(lateOnNewYearsEve, Duration.ofMinutes(10), java.time.ZoneId.of("UTC")))
                .isEqualTo("Jan 1, 2027, 12:05 AM UTC");
    }

    @Test
    void theTimeIsInEnglishWhateverTheLanguageOfTheServerIs() {
        java.util.Locale before = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.KOREAN);

            assertThat(MailService.until(NOON_IN_NEW_YORK, Duration.ofMinutes(10), java.time.ZoneId.of("America/New_York")))
                    .isEqualTo("Dec 4, 2026, 12:10 PM EST");
        } finally {
            java.util.Locale.setDefault(before);
        }
    }

    @Test
    void theEmailValidationMailTellsHowLongAndUntilWhenItsLinkIsValid() throws Exception {
        MailService service = service("${emailValidationValidity}|${emailValidationValidUntil}", "https://score.example.com", "");
        theClockIs(service, NOON_IN_NEW_YORK, "America/New_York");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendEmailValidation(REQUESTER, "token", Duration.ofMinutes(10));

            assertThat(bodyOf(sent(transport))).isEqualTo("10 minutes|Dec 4, 2026, 12:10 PM EST");
        }
    }

    @Test
    void theRequestsTellUntilWhenTheirLinkIsValid() throws Exception {
        MailService service = service("${requestValidity}|${requestValidUntil}", "https://score.example.com", "");
        theClockIs(service, NOON_IN_NEW_YORK, "America/New_York");
        var acc = new org.oagi.score.gateway.http.api.cc_management.model.CcOwnershipSubject(
                "ACC", BigInteger.valueOf(9), "Party", null, null, null,
                org.oagi.score.gateway.http.api.cc_management.model.CcState.WIP);
        var biePackage = mock(org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageSummaryRecord.class);
        when(biePackage.biePackageId()).thenReturn(new BiePackageId(BigInteger.valueOf(3)));
        String expected = "3 days|Dec 7, 2026, 12:00 PM EST";
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendBieOwnershipTransferRequest(REQUESTER, OWNER, bie(7, "Order. Order", "Order", "OAGIS", "10.12"),
                    "tok", Duration.ofDays(3));
            assertThat(bodyOf(sent(transport))).isEqualTo(expected);
        }
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendBiePackageOwnershipTransferRequest(REQUESTER, OWNER, biePackage, "tok", Duration.ofDays(3));
            assertThat(bodyOf(sent(transport))).isEqualTo(expected);
        }
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendCcOwnershipTransferRequest(REQUESTER, OWNER, acc, "tok", Duration.ofDays(3));
            assertThat(bodyOf(sent(transport))).isEqualTo(expected);
        }
    }

    @Test
    void theAcceptanceHoldsTheLinkOfTheBieAndOfThePackageFromTheServer() throws Exception {
        MailService service = service(
                "${bieLink}|${bieDen}|${biePackageLink}|${biePackageVersionName}|${biePackageVersionId}|${biePackageName}",
                "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendMail(REQUESTER, service.bieOwnershipTransferAcceptance(
                    OWNER, bie(7, "Order. Order", "Order", "OAGIS", "10.12")));
            assertThat(bodyOf(sent(transport))).startsWith("https://score.example.com/profile_bie/7|Order. Order|");
        }
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendMail(REQUESTER, service.biePackageOwnershipTransferAcceptance(
                    OWNER, new BiePackageId(BigInteger.valueOf(3)), "Pack <i>", "v1 <b>", "2"));
            assertThat(bodyOf(sent(transport)))
                    .contains("|https://score.example.com/bie_package/3|v1 &lt;b&gt;|2|Pack &lt;i&gt;");
        }
    }

    @Test
    void theMailsAboutACoreComponentHoldTheLinkOfItsTypeFromTheServer() throws Exception {
        MailService service = service("${ccLink}|${ccDen}|${ccType}|${ccReleaseNum}|${requestToken}",
                "https://score.example.com", "");
        var acc = new org.oagi.score.gateway.http.api.cc_management.model.CcOwnershipSubject(
                "ACC", BigInteger.valueOf(9), "Party <b>", null, null, null,
                org.oagi.score.gateway.http.api.cc_management.model.CcState.WIP);
        var dt = new org.oagi.score.gateway.http.api.cc_management.model.CcOwnershipSubject(
                "DT", BigInteger.valueOf(4), "Code. Type", null, null, null,
                org.oagi.score.gateway.http.api.cc_management.model.CcState.WIP);
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendMail(REQUESTER, service.ccOwnershipTransferAcceptance(OWNER, acc));
            assertThat(bodyOf(sent(transport))).startsWith("https://score.example.com/core_component/acc/9|Party &lt;b&gt;|ACC||");
        }
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendCcOwnershipTransferRequest(REQUESTER, OWNER, dt, "tok-2", Duration.ofDays(3));
            assertThat(bodyOf(sent(transport))).isEqualTo("https://score.example.com/data_type/4|Code. Type|DT||tok-2");
        }
    }

    @Test
    void theEmailValidationLinkIsTheServersAndHoldsTheTokenEncoded() throws Exception {
        MailService service = service("${emailValidationLink}", "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendEmailValidation(REQUESTER, "a+b/c=", Duration.ofMinutes(10));

            MimeMessage message = sent(transport);
            assertThat(message.getAllRecipients()[0].toString()).contains("asker@example.com");
            assertThat(bodyOf(message)).isEqualTo("https://score.example.com/settings/email_validation?q=a%2Bb%2Fc%3D");
        }
    }

    @Test
    void theTestMailGoesToTheUserWhoAsksForIt() throws Exception {
        MailService service = service("${recipient}", "", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendTestMail(REQUESTER);

            MimeMessage message = sent(transport);
            assertThat(message.getAllRecipients()[0].toString()).contains("asker@example.com");
            assertThat(bodyOf(message)).isEqualTo("asker (Asker)");
        }
    }

    @Test
    void aMissingRecipientIsRefusedBeforeAnythingIsSent() {
        MailService service = service(HTML, "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            assertThatThrownBy(() -> service.sendMail(REQUESTER, service.bieOwnershipTransferAcceptance(
                    null, bie(1, "Order. Order", "Order", "OAGIS", "10.12"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("The mail has no recipient.");
            transport.verify(() -> Transport.send(any(MimeMessage.class)), never());
        }
    }

    @Test
    void theRequestAndTheAcceptanceNameTheBieByItsDenItsPropertyTermItsLibraryAndItsRelease() throws Exception {
        MailService service = service("${bieDen}|${biePropertyTerm}|${bieLibraryName}|${bieReleaseNum}",
                "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendBieOwnershipTransferRequest(REQUESTER, OWNER,
                    bie(7, "Purchase Order. Purchase Order", "Purchase Order", "My <Library>", "10.12"), "tok-1", Duration.ofDays(3));
            assertThat(bodyOf(sent(transport)))
                    .isEqualTo("Purchase Order. Purchase Order|Purchase Order|My &lt;Library&gt;|10.12");
        }
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendMail(REQUESTER, service.bieOwnershipTransferAcceptance(
                    OWNER, bie(7, "Order. Order", "Order", "connectSpec", "Working")));
            assertThat(bodyOf(sent(transport))).isEqualTo("Order. Order|Order|connectSpec|Working");
        }
    }

    private static final String CONNECT_TIMEOUT = "Couldn't connect to host, port: smtp.gmail.com, 587; timeout 10000";

    @Test
    void aMailServerThatCannotBeReachedIsToldToAUserWithoutTheNameOfTheServer() {
        MailService service = service(HTML, "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            transport.when(() -> Transport.send(any(MimeMessage.class)))
                    .thenThrow(new MessagingException(CONNECT_TIMEOUT, new java.net.SocketTimeoutException("Connect timed out")));

            assertThatThrownBy(() -> service.sendMail(REQUESTER, service.bieOwnershipTransferAcceptance(
                    OWNER, bie(1, "Order. Order", "Order", "OAGIS", "10.12"))))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageStartingWith("The mail server cannot be reached.")
                    .hasMessageNotContaining("smtp.gmail.com")
                    .hasMessageNotContaining("The email cannot be sent for the following reason")
                    .hasCauseInstanceOf(MessagingException.class);
        }
    }

    @Test
    void anAdministratorIsToldTheReasonToo() {
        MailService service = service(HTML, "https://score.example.com", "");
        ScoreUser administrator = new ScoreUser(new UserId(BigInteger.TEN), "admin", "Admin", "admin@example.com", true,
                List.of(ScoreRole.ADMINISTRATOR));
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            transport.when(() -> Transport.send(any(MimeMessage.class)))
                    .thenThrow(new MessagingException(CONNECT_TIMEOUT, new java.net.SocketTimeoutException("Connect timed out")));

            assertThatThrownBy(() -> service.sendMail(administrator, service.bieOwnershipTransferAcceptance(
                    OWNER, bie(1, "Order. Order", "Order", "OAGIS", "10.12"))))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageStartingWith("The mail server cannot be reached.")
                    .hasMessageEndingWith("Detail: " + CONNECT_TIMEOUT);
        }
    }

    @Test
    void aSenderWithoutAnEmailAddressIsToldWhatToDo() {
        MailService service = service(HTML, "https://score.example.com", "");
        ScoreUser noEmail = new ScoreUser(new UserId(BigInteger.ONE), "asker", "Asker", null, true, List.of(ScoreRole.END_USER));
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            assertThatThrownBy(() -> service.sendMail(noEmail, service.bieOwnershipTransferAcceptance(
                    OWNER, bie(1, "Order. Order", "Order", "OAGIS", "10.12"))))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("You have no e-mail address, and the mail is sent from it. Add one in the Personal Info of your account.");
            transport.verify(() -> Transport.send(any(MimeMessage.class)), never());
        }
    }

    @Test
    void aRecipientWithoutAnEmailAddressIsNamedAndNotBlamedOnTheSender() {
        MailService service = service(HTML, "https://score.example.com", "");
        ScoreUser noEmail = new ScoreUser(new UserId(BigInteger.TWO), "owner", "Owner", null, true, List.of(ScoreRole.END_USER));
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            assertThatThrownBy(() -> service.sendMail(REQUESTER, service.bieOwnershipTransferAcceptance(
                    noEmail, bie(1, "Order. Order", "Order", "OAGIS", "10.12"))))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("The mail cannot be sent to 'owner': they have not registered an e-mail address.");
            transport.verify(() -> Transport.send(any(MimeMessage.class)), never());
        }
    }

    @Test
    void aBieWithoutALibraryOrAReleaseIsToldWithoutThem() throws Exception {
        MailService service = service("[${bieLibraryName}][${bieReleaseNum}]", "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendBieOwnershipTransferRequest(REQUESTER, OWNER, bie(7, "Order. Order", "Order", null, null), "tok-1", Duration.ofDays(3));
            assertThat(bodyOf(sent(transport))).isEqualTo("[][]");
        }
    }

    @Test
    void theEmailValidationMailSaysHowLongTheLinkIsValid() throws Exception {
        MailService service = service("${emailValidationValidity}", "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendEmailValidation(REQUESTER, "t", Duration.ofMinutes(10));
            assertThat(bodyOf(sent(transport))).isEqualTo("10 minutes");
        }
    }

    @Test
    void aValidityIsToldInTheUnitThatFitsIt() {
        assertThat(MailService.describe(Duration.ofMinutes(10))).isEqualTo("10 minutes");
        assertThat(MailService.describe(Duration.ofMinutes(1))).isEqualTo("1 minute");
        assertThat(MailService.describe(Duration.ofMinutes(90))).isEqualTo("90 minutes");
        assertThat(MailService.describe(Duration.ofHours(1))).isEqualTo("1 hour");
        assertThat(MailService.describe(Duration.ofHours(24))).isEqualTo("1 day");
        assertThat(MailService.describe(Duration.ofDays(2))).isEqualTo("2 days");
        assertThat(MailService.describe(Duration.ofSeconds(20))).isEqualTo("1 minute");
    }

    @Test
    void theSenderAndTheRecipientAreTheLoginIdWithTheNameWhenThereIsOne() throws Exception {
        ScoreUser noName = new ScoreUser(new UserId(BigInteger.TEN), "nameless", null, "n@example.com", true, List.of());
        ScoreUser blankName = new ScoreUser(new UserId(BigInteger.TEN), "blank", "  ", "b@example.com", true, List.of());
        assertThat(MailService.userLabel(REQUESTER)).isEqualTo("asker (Asker)");
        assertThat(MailService.userLabel(noName)).isEqualTo("nameless");
        assertThat(MailService.userLabel(blankName)).isEqualTo("blank");
        // Only the first name: what follows it is left out.
        ScoreUser twoNames = new ScoreUser(new UserId(BigInteger.TEN), "alice", "  Alice  Kim ", "a@example.com", true, List.of());
        assertThat(MailService.userLabel(twoNames)).isEqualTo("alice (Alice)");
        ScoreUser sameAsLoginId = new ScoreUser(new UserId(BigInteger.TEN), "alice", "Alice Kim", "a@example.com", true, List.of());
        assertThat(MailService.userLabel(sameAsLoginId)).isEqualTo("alice (Alice)");
        ScoreUser loginIdIsTheFirstName = new ScoreUser(new UserId(BigInteger.TEN), "bob", "Bob Lee", "b@example.com", true, List.of());
        assertThat(MailService.userLabel(loginIdIsTheFirstName)).isEqualTo("bob (Bob)");
        ScoreUser nameIsTheLoginId = new ScoreUser(new UserId(BigInteger.TEN), "carol", "carol", "c@example.com", true, List.of());
        assertThat(MailService.userLabel(nameIsTheLoginId)).isEqualTo("carol");

        MailService service = service("${sender}|${senderLoginId}|${senderName}|${recipient}|${recipientLoginId}|${recipientName}",
                "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendMail(REQUESTER, service.bieOwnershipTransferAcceptance(
                    noName, bie(1, "Order. Order", "Order", "OAGIS", "10.12")));
            assertThat(bodyOf(sent(transport))).isEqualTo("asker (Asker)|asker|Asker|nameless|nameless|");
        }
    }
}
