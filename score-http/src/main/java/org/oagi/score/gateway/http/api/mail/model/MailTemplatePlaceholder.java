package org.oagi.score.gateway.http.api.mail.model;

/** A value that the server fills in a mail template, written {@code ${name}} in it. */
public record MailTemplatePlaceholder(String name, String description, String sample) {
}
