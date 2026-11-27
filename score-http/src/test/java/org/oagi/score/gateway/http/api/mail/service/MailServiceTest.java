package org.oagi.score.gateway.http.api.mail.service;

import jakarta.mail.Transport;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.jooq.DSLContext;
import org.jooq.Result;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.TextTemplateRecord;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.TEXT_TEMPLATE;

class MailServiceTest {

    private static final ScoreUser REQUESTER = new ScoreUser(new UserId(BigInteger.ONE), "asker", "Asker",
            "asker@example.com", true, List.of(ScoreRole.END_USER));
    private static final ScoreUser OWNER = new ScoreUser(new UserId(BigInteger.TWO), "owner", "Owner",
            "owner@example.com", true, List.of(ScoreRole.END_USER));

    private static final String HTML = "<p>${recipient} ${sender}</p><a href=\"${bie_link}\">${bie_name}</a>"
            + "<a href=\"${bie_link}/accept?topLevelAsbiepId=${topLevelAsbiepId}&targetLoginId=${targetLoginId}\">accept</a>";

    private static MailService service(String template, String webBaseUrl, String githubWebBaseUrl) {
        TextTemplateRecord record = new TextTemplateRecord();
        record.setName("any");
        record.setSubject("Subject");
        record.setContentType("text/html");
        record.setTemplate(template);

        DSLContext dslContext = DSL.using(new MockConnection(context -> {
            Result<TextTemplateRecord> result = DSL.using(SQLDialect.MARIADB).newResult(TEXT_TEMPLATE);
            result.add(record);
            return new MockResult[]{new MockResult(1, result)};
        }), SQLDialect.MARIADB);

        ApplicationConfigurationQueryService configuration = mock(ApplicationConfigurationQueryService.class);
        when(configuration.getProperty(any(), eq("score.mail.smtp.host"))).thenReturn("localhost");
        when(configuration.getProperty(any(), eq("score.mail.smtp.auth.method"))).thenReturn("Password");
        when(configuration.getProperty(any(), eq("score.mail.smtp.auth.username"))).thenReturn("user");
        when(configuration.getProperty(any(), eq("score.mail.smtp.auth.password"))).thenReturn("password");
        when(configuration.getBooleanProperty(any(), anyString(), anyBoolean())).thenReturn(false);
        when(configuration.getIntProperty(any(), anyString(), anyInt())).thenReturn(25);

        MailService service = new MailService();
        ReflectionTestUtils.setField(service, "applicationConfigurationService", configuration);
        ReflectionTestUtils.setField(service, "dslContext", dslContext);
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
        MailService service = service("${email_validation_link}", "", " ");
        assertThatThrownBy(() -> service.webLink("/x")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.sendEmailValidation(REQUESTER, "token")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theRequestForTheTransferOfABieHoldsTheLinksAndTheNameOfTheServer() throws Exception {
        MailService service = service(HTML, "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendBieOwnershipTransferRequest(REQUESTER, OWNER,
                    new TopLevelAsbiepId(BigInteger.valueOf(7)), "Order <i>Details</i>");

            MimeMessage message = sent(transport);
            assertThat(message.getAllRecipients()[0].toString()).contains("owner@example.com");
            assertThat(bodyOf(message))
                    .contains("<a href=\"https://score.example.com/profile_bie/7\">Order &lt;i&gt;Details&lt;/i&gt;</a>")
                    .contains("href=\"https://score.example.com/profile_bie/7/accept?topLevelAsbiepId=7&targetLoginId=asker\"")
                    .doesNotContain("<i>");
        }
    }

    @Test
    void aLoginIdIsEncodedInTheLinkOfTheRequest() throws Exception {
        MailService service = service(HTML, "https://score.example.com", "");
        ScoreUser asker = new ScoreUser(new UserId(BigInteger.ONE), "a&b=\"c d\"", "Asker",
                "asker@example.com", true, List.of(ScoreRole.END_USER));
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendBieOwnershipTransferRequest(asker, OWNER, new TopLevelAsbiepId(BigInteger.valueOf(7)), "Order");

            assertThat(bodyOf(sent(transport))).contains("targetLoginId=a%26b%3D%22c+d%22\"");
        }
    }

    @Test
    void theAcceptanceHoldsTheLinkOfTheBieAndOfThePackageFromTheServer() throws Exception {
        MailService service = service(
                "${bie_link}|${bie_name}|${bie_package_link}|${bie_package_version_name}|${bie_package_version_id}",
                "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendMail(REQUESTER, service.bieOwnershipTransferAcceptance(
                    OWNER, new TopLevelAsbiepId(BigInteger.valueOf(7)), "Order"));
            assertThat(bodyOf(sent(transport))).startsWith("https://score.example.com/profile_bie/7|Order|");
        }
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendMail(REQUESTER, service.biePackageOwnershipTransferAcceptance(
                    OWNER, new BiePackageId(BigInteger.valueOf(3)), "v1 <b>", "2"));
            assertThat(bodyOf(sent(transport)))
                    .contains("|https://score.example.com/bie_package/3|v1 &lt;b&gt;|2");
        }
    }

    @Test
    void theEmailValidationLinkIsTheServersAndHoldsTheTokenEncoded() throws Exception {
        MailService service = service("${email_validation_link}", "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            service.sendEmailValidation(REQUESTER, "a+b/c=");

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
            assertThat(bodyOf(message)).isEqualTo("asker");
        }
    }

    @Test
    void aMissingRecipientIsRefusedBeforeAnythingIsSent() {
        MailService service = service(HTML, "https://score.example.com", "");
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            assertThatThrownBy(() -> service.sendMail(REQUESTER, service.bieOwnershipTransferAcceptance(
                    null, new TopLevelAsbiepId(BigInteger.ONE), "Order")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Not found a recipient.");
            transport.verify(() -> Transport.send(any(MimeMessage.class)), never());
        }
    }
}
