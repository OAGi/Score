package org.oagi.score.gateway.http.api.mail.controller.payload;

public record MailTemplateUpdateRequest(String subject, String contentType, String template) {
}
