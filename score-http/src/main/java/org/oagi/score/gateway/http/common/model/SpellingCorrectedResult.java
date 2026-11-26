package org.oagi.score.gateway.http.common.model;

import jakarta.annotation.Nullable;

import org.oagi.score.gateway.http.api.abbreviation_management.model.RelatedQuery;

import java.util.List;

/**
 * The result of a search that may have corrected the spelling of what was searched for.
 *
 * @param correctedQuery the search term that the result is of, when it is not the requested one
 * @param alsoSearchedAs the other terms that were searched, each with how it is related to the term for as well, because they mean the same as the term that
 *                       the result is of, such as the abbreviation of a phrase
 */
public record SpellingCorrectedResult<T>(ResultAndCount<T> result, @Nullable String correctedQuery,
                                         List<RelatedQuery> alsoSearchedAs) {

    public SpellingCorrectedResult(ResultAndCount<T> result, @Nullable String correctedQuery) {
        this(result, correctedQuery, List.of());
    }

    public SpellingCorrectedResult<T> withAlsoSearchedAs(List<RelatedQuery> alsoSearchedAs) {
        return new SpellingCorrectedResult<>(result, correctedQuery, alsoSearchedAs);
    }
}
