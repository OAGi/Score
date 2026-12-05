package org.oagi.score.gateway.http.api.mail.repository;

import org.oagi.score.gateway.http.api.mail.model.TextTemplate;

public interface TextTemplateCommandRepository {

    /** Replaces the template of that name, or adds it when there is none. */
    void upsert(TextTemplate textTemplate);

}
