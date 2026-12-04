package org.oagi.score.gateway.http.api.mail.repository;

import org.oagi.score.gateway.http.api.mail.model.TextTemplate;

import java.util.Optional;

public interface TextTemplateQueryRepository {

    Optional<TextTemplate> findByName(String name);

}
