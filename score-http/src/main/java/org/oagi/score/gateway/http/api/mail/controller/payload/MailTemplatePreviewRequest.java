package org.oagi.score.gateway.http.api.mail.controller.payload;

/** The content that is being edited, which is not saved yet. */
public record MailTemplatePreviewRequest(String contentType, String template) {
}
