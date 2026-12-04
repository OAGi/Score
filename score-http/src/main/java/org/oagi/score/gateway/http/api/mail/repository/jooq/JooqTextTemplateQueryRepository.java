package org.oagi.score.gateway.http.api.mail.repository.jooq;

import org.jooq.DSLContext;
import org.oagi.score.gateway.http.api.mail.model.TextTemplate;
import org.oagi.score.gateway.http.api.mail.repository.TextTemplateQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.JooqBaseRepository;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.util.Optional;

import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.TEXT_TEMPLATE;

public class JooqTextTemplateQueryRepository extends JooqBaseRepository implements TextTemplateQueryRepository {

    public JooqTextTemplateQueryRepository(DSLContext dslContext, ScoreUser requester, RepositoryFactory repositoryFactory) {
        super(dslContext, requester, repositoryFactory);
    }

    @Override
    public Optional<TextTemplate> findByName(String name) {
        return dslContext().select(TEXT_TEMPLATE.NAME, TEXT_TEMPLATE.SUBJECT, TEXT_TEMPLATE.CONTENT_TYPE, TEXT_TEMPLATE.TEMPLATE)
                .from(TEXT_TEMPLATE)
                .where(TEXT_TEMPLATE.NAME.eq(name))
                .fetchOptional(record -> new TextTemplate(
                        record.get(TEXT_TEMPLATE.NAME), record.get(TEXT_TEMPLATE.SUBJECT),
                        record.get(TEXT_TEMPLATE.CONTENT_TYPE), record.get(TEXT_TEMPLATE.TEMPLATE)));
    }

}
