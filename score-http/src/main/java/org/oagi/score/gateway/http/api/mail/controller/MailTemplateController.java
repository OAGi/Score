package org.oagi.score.gateway.http.api.mail.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.oagi.score.gateway.http.api.mail.controller.payload.MailTemplatePreviewRequest;
import org.oagi.score.gateway.http.api.mail.controller.payload.MailTemplatePreviewResponse;
import org.oagi.score.gateway.http.api.mail.controller.payload.MailTemplateUpdateRequest;
import org.oagi.score.gateway.http.api.mail.model.MailTemplateInfo;
import org.oagi.score.gateway.http.api.mail.service.MailService;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * The mail templates, for an administrator to see and edit. It is apart from {@link MailController}, whose endpoints send a
 * mail and so take no template name from the caller: nothing here sends a mail.
 */
@RestController
@Tag(name = "Mail Templates", description = "API for the templates of the mails of the application")
@RequestMapping("/mail/templates")
public class MailTemplateController {

    @Autowired
    private MailService mailService;

    @Autowired
    private SessionService sessionService;

    /** The mail templates of the application, for an administrator to edit. */
    @GetMapping
    public List<MailTemplateInfo> getMailTemplates(@AuthenticationPrincipal AuthenticatedPrincipal requester) {
        return mailService.getMailTemplates(sessionService.asScoreUser(requester));
    }

    /** Stores the subject, the content type and the content of a mail template. */
    @PutMapping(value = "/{name}")
    public ResponseEntity<Void> updateMailTemplate(
            @AuthenticationPrincipal AuthenticatedPrincipal requester,
            @PathVariable("name") String name,
            @RequestBody MailTemplateUpdateRequest request) {

        mailService.updateMailTemplate(sessionService.asScoreUser(requester), name,
                request.subject(), request.contentType(), request.template());
        return ResponseEntity.noContent().build();
    }

    /** The content that is being edited, as the recipient would see it; nothing is stored. */
    @PostMapping(value = "/{name}/preview")
    public MailTemplatePreviewResponse previewMailTemplate(
            @AuthenticationPrincipal AuthenticatedPrincipal requester,
            @PathVariable("name") String name,
            @RequestBody MailTemplatePreviewRequest request) {

        return new MailTemplatePreviewResponse(mailService.previewMailTemplate(
                sessionService.asScoreUser(requester), name, request.contentType(), request.template()));
    }

}
