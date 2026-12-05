package org.oagi.score.gateway.http.api.mail.controller.payload;

/** @param content the body of the mail, with sample values in the placeholders */
public record MailTemplatePreviewResponse(String content) {
}
