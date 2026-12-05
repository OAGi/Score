package org.oagi.score.gateway.http.api.mail.model;

import java.util.List;

/** A mail template of the application with what an administrator needs to edit it: the placeholders it can use. */
public record MailTemplateInfo(String name, String title, String subject, String contentType, String template,
                               List<MailTemplatePlaceholder> placeholders) {
}
