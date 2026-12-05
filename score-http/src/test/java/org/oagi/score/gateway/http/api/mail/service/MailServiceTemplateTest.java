package org.oagi.score.gateway.http.api.mail.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.mail.model.MailTemplateInfo;
import org.oagi.score.gateway.http.api.mail.model.TextTemplate;
import org.oagi.score.gateway.http.api.mail.repository.TextTemplateCommandRepository;
import org.oagi.score.gateway.http.api.mail.repository.TextTemplateQueryRepository;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** What an administrator can do with the mail templates, and what is refused. */
class MailServiceTemplateTest {

    private final ScoreUser admin = new ScoreUser(new UserId(BigInteger.ONE), "admin", "Admin",
            "admin@example.com", true, List.of(ScoreRole.ADMINISTRATOR));
    private final ScoreUser endUser = new ScoreUser(new UserId(BigInteger.TEN), "tester", "Tester",
            "tester@example.com", false, List.of(ScoreRole.END_USER));

    private TextTemplateQueryRepository query;
    private TextTemplateCommandRepository command;
    private MailService service;

    @BeforeEach
    void setUp() {
        query = mock(TextTemplateQueryRepository.class);
        command = mock(TextTemplateCommandRepository.class);
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.textTemplateQueryRepository(any())).thenReturn(query);
        when(repositoryFactory.textTemplateCommandRepository(any())).thenReturn(command);
        service = new MailService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        when(query.findByName(any())).thenReturn(Optional.empty());
    }

    @Test
    void everyMailTheApplicationSendsIsListedWithItsPlaceholders() {
        when(query.findByName("email-validation")).thenReturn(Optional.of(new TextTemplate(
                "email-validation", "Verify", "text/html", "<a href=\"${emailValidationLink}\">x</a>")));

        List<MailTemplateInfo> templates = service.getMailTemplates(admin);

        assertEquals(List.of("test", "email-validation", "bie-ownership-transfer-request",
                        "bie-ownership-transfer-acceptance", "bie-package-ownership-transfer-request",
                        "bie-package-ownership-transfer-acceptance", "cc-ownership-transfer-request",
                        "cc-ownership-transfer-acceptance"),
                templates.stream().map(MailTemplateInfo::name).toList());
        MailTemplateInfo validation = templates.get(1);
        assertEquals("Verify", validation.subject());
        assertTrue(validation.placeholders().stream().anyMatch(p -> p.name().equals("emailValidationLink")));
        assertTrue(validation.placeholders().stream().anyMatch(p -> p.name().equals("recipientName")));
        // One that is not stored yet is empty, and is HTML.
        assertEquals("", templates.get(0).template());
        assertEquals("text/html", templates.get(0).contentType());
    }

    @Test
    void aTemplateIsStoredWithATrimmedSubject() {
        service.updateMailTemplate(admin, "bie-ownership-transfer-acceptance", " Accepted ", "text/html",
                "<p>${bieDen} ${bieLink} ${recipientName}</p>");

        verify(command).upsert(new TextTemplate("bie-ownership-transfer-acceptance", "Accepted", "text/html",
                "<p>${bieDen} ${bieLink} ${recipientName}</p>"));
    }

    @Test
    void aPlaceholderThatTheMailDoesNotFillIsRefusedByName() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.updateMailTemplate(
                admin, "email-validation", "S", "text/html", "${emailValidationLink} ${bieDen} ${ typo }"));

        assertTrue(e.getMessage().contains("${bieDen}") && e.getMessage().contains("${typo}"), e.getMessage());
        assertFalse(e.getMessage().contains("emailValidationLink"), e.getMessage());
        verifyNoInteractions(command);
    }

    @Test
    void aPlaceholderThatIsNotClosedIsRefused() {
        for (String content : new String[]{"<p>${recipient</p>", "${recipient ${sender}", "${"}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> service.updateMailTemplate(admin, "test", "S", "text/html", content), content);
            assertTrue(e.getMessage().contains("not closed"), e.getMessage());
        }
        verifyNoInteractions(command);
    }

    @Test
    void aDefaultAndAnEscapedPlaceholderAreNotCounted() {
        assertDoesNotThrow(() -> service.updateMailTemplate(admin, "test", "S", "text/plain",
                "${recipient:-friend} $${literal}"));
    }

    @Test
    void aBadSubjectContentTypeContentOrNameIsRefused() {
        String longSubject = "s".repeat(201);

        assertThrows(IllegalArgumentException.class, () -> service.updateMailTemplate(admin, "test", " ", "text/html", "x"));
        assertThrows(IllegalArgumentException.class, () -> service.updateMailTemplate(admin, "test", longSubject, "text/html", "x"));
        assertThrows(IllegalArgumentException.class, () -> service.updateMailTemplate(admin, "test", "S", "application/json", "x"));
        assertThrows(IllegalArgumentException.class, () -> service.updateMailTemplate(admin, "test", "S", "text/html", " "));
        assertThrows(IllegalArgumentException.class,
                () -> service.updateMailTemplate(admin, "no-such-template", "S", "text/html", "x"));
        verifyNoInteractions(command);
    }

    @Test
    void thePreviewFillsTheSamplesAndEscapesThemInHtmlOnly() {
        String html = service.previewMailTemplate(admin, "bie-ownership-transfer-acceptance", "text/html",
                "<b>${bieDen}</b> ${sender}");
        assertEquals("<b>Purchase Order. Purchase Order</b> alice (Alice)", html);

        String text = service.previewMailTemplate(admin, "email-validation", "text/plain", "${emailValidationLink}");
        assertTrue(text.startsWith("https://"), text);
        // A placeholder that is not filled stays as it is, so the preview shows the mistake.
        assertEquals("${nope}", service.previewMailTemplate(admin, "test", "text/plain", "${nope}"));
        verifyNoInteractions(command);
    }

    @Test
    void onlyAnAdministratorCanSeeEditOrPreview() {
        assertThrows(AccessControlException.class, () -> service.getMailTemplates(endUser));
        assertThrows(AccessControlException.class,
                () -> service.updateMailTemplate(endUser, "test", "S", "text/html", "x"));
        assertThrows(AccessControlException.class,
                () -> service.previewMailTemplate(endUser, "test", "text/html", "x"));
        verifyNoInteractions(command);
    }
}
