package org.oagi.score.gateway.http.common.model;

import jakarta.annotation.Nullable;

/**
 * The result of a search that may have corrected the spelling of what was searched for.
 *
 * @param correctedQuery the search term that the result is of, when it is not the requested one
 */
public record SpellingCorrectedResult<T>(ResultAndCount<T> result, @Nullable String correctedQuery) {
}
