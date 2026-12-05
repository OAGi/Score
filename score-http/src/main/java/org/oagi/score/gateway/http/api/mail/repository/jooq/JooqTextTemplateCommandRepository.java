package org.oagi.score.gateway.http.api.mail.repository.jooq;

import org.jooq.DSLContext;
import org.oagi.score.gateway.http.api.mail.model.TextTemplate;
import org.oagi.score.gateway.http.api.mail.repository.TextTemplateCommandRepository;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.JooqBaseRepository;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.TEXT_TEMPLATE;

public class JooqTextTemplateCommandRepository extends JooqBaseRepository implements TextTemplateCommandRepository {

    public JooqTextTemplateCommandRepository(DSLContext dslContext, ScoreUser requester, RepositoryFactory repositoryFactory) {
        super(dslContext, requester, repositoryFactory);
    }

    @Override
    public void upsert(TextTemplate textTemplate) {
        int updated = dslContext().update(TEXT_TEMPLATE)
                .set(TEXT_TEMPLATE.SUBJECT, textTemplate.subject())
                .set(TEXT_TEMPLATE.CONTENT_TYPE, textTemplate.contentType())
                .set(TEXT_TEMPLATE.TEMPLATE, textTemplate.template())
                .where(TEXT_TEMPLATE.NAME.eq(textTemplate.name()))
                .execute();
        if (updated == 0) {
            dslContext().insertInto(TEXT_TEMPLATE)
                    .set(TEXT_TEMPLATE.NAME, textTemplate.name())
                    .set(TEXT_TEMPLATE.SUBJECT, textTemplate.subject())
                    .set(TEXT_TEMPLATE.CONTENT_TYPE, textTemplate.contentType())
                    .set(TEXT_TEMPLATE.TEMPLATE, textTemplate.template())
                    .execute();
        }
    }

}
