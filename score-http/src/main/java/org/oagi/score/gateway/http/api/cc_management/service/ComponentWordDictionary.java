package org.oagi.score.gateway.http.api.cc_management.service;

import org.oagi.score.gateway.http.common.filter.CachedNameWordDictionary;
import org.oagi.score.gateway.http.common.filter.NameWordDictionary;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * The words of the core components. A list of other things, such as business terms, does not correct a word that a
 * component has, because it is a real word even when nothing in that list has it.
 */
@Component
public class ComponentWordDictionary {

    private final CachedNameWordDictionary dictionary = new CachedNameWordDictionary();

    @Autowired
    private RepositoryFactory repositoryFactory;

    public NameWordDictionary get(ScoreUser requester) {
        return dictionary.get(() -> repositoryFactory.ccQueryRepository(requester).getDistinctDenList());
    }
}
