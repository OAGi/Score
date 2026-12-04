package org.oagi.score.gateway.http.api.mail.model;

/** A named text template: the subject, the content type ({@code text/html} or {@code text/plain}) and the body with placeholders. */
public record TextTemplate(String name, String subject, String contentType, String template) {
}
