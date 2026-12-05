package org.oagi.score.gateway.http.api.library_management.repository.criteria;

import lombok.With;
import org.oagi.score.gateway.http.common.model.DateRangeCriteria;

import java.util.Collection;

public record LibraryListFilterCriteria(String type, @With String name, String organization, String description,
                                        String domain, String state,
                                        Collection<String> updaterLoginIdSet,
                                        DateRangeCriteria lastUpdatedTimestampRange,
                                        // The search of the external API, which is no screen: the term is looked for as it is written, and the matches
                                        // are not ordered by how close they are to it.
                                        @With boolean plainTextSearch) {

    /** The criteria of a search of a screen. */
    public LibraryListFilterCriteria(String type,
            String name,
            String organization,
            String description,
            String domain,
            String state,
            Collection<String> updaterLoginIdSet,
            DateRangeCriteria lastUpdatedTimestampRange) {
        this(type,
                name,
                organization,
                description,
                domain,
                state,
                updaterLoginIdSet,
                lastUpdatedTimestampRange,
                false);
    }

}
