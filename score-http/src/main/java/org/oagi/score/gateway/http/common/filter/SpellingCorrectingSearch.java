package org.oagi.score.gateway.http.common.filter;

import org.oagi.score.gateway.http.api.abbreviation_management.service.AbbreviationDictionary;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.SpellingCorrectedResult;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Searches again with the spelling of the search term corrected when a search finds nothing. One instance is kept for
 * each list that is searched this way, because it keeps the {@link NameWordDictionary} of that list.
 */
public class SpellingCorrectingSearch {

    private final CachedNameWordDictionary dictionary = new CachedNameWordDictionary();

    /**
     * @param requested  the result of the requested search
     * @param searchTerm the term of the requested search, if it has one
     * @param searchBy   the requested search with another term in place of its own
     * @param names      the names whose words a term is corrected with. A word that one of them contains is never
     *                   corrected, so they should include every name that makes a word a real one.
     */
    public <T> SpellingCorrectedResult<T> search(
            ResultAndCount<T> requested, String searchTerm,
            Function<String, ResultAndCount<T>> searchBy, Supplier<Collection<String>> names) {

        return search(requested, searchTerm, searchBy, names, () -> null);
    }

    /**
     * Like {@link #search(ResultAndCount, String, Function, Supplier)}, but a word of {@code otherRealWords} is not
     * corrected either, although the term is only corrected to words of {@code names}.
     */
    public <T> SpellingCorrectedResult<T> search(
            ResultAndCount<T> requested, String searchTerm,
            Function<String, ResultAndCount<T>> searchBy, Supplier<Collection<String>> names,
            Supplier<NameWordDictionary> otherRealWords) {

        return search(requested, searchTerm, searchBy, names, otherRealWords, term -> List.of());
    }

    /**
     * Like {@link #search(ResultAndCount, String, Function, Supplier, Supplier)}, but the terms of
     * {@code otherSuggestions} are tried first, before those that correct the words of the term.
     */
    public <T> SpellingCorrectedResult<T> search(
            ResultAndCount<T> requested, String searchTerm,
            Function<String, ResultAndCount<T>> searchBy, Supplier<Collection<String>> names,
            Supplier<NameWordDictionary> otherRealWords, Function<String, List<String>> otherSuggestions) {

        if (requested.count() > 0 || !StringUtils.hasLength(searchTerm)) {
            return new SpellingCorrectedResult<>(requested, null);
        }

        Set<String> suggestions = new LinkedHashSet<>(otherSuggestions.apply(searchTerm));
        suggestions.addAll(dictionary.get(names).suggest(searchTerm, otherRealWords.get()));
        for (String suggestion : suggestions) {
            // The other filters still apply, so a suggestion may find nothing either.
            ResultAndCount<T> suggested = searchBy.apply(suggestion);
            if (suggested.count() > 0) {
                return new SpellingCorrectedResult<>(suggested, suggestion);
            }
        }
        return new SpellingCorrectedResult<>(requested, null);
    }

    /**
     * Like {@link #search(ResultAndCount, String, Function, Supplier, Supplier)}, for a list whose library has
     * abbreviations: a term that is close to what one is spelled out as is tried first, and the result tells which other
     * terms the list was searched for as well, see {@link SpellingCorrectedResult#alsoSearchedAs()}.
     */
    public <T> SpellingCorrectedResult<T> search(
            ResultAndCount<T> requested, String searchTerm,
            Function<String, ResultAndCount<T>> searchBy, Supplier<Collection<String>> names,
            Supplier<NameWordDictionary> otherRealWords, AbbreviationDictionary abbreviations) {

        SpellingCorrectedResult<T> result = search(
                requested, searchTerm, searchBy, names, otherRealWords, abbreviations::similarExpansions);
        // What the list is of, with its abbreviations or what they stand for searched as well.
        String searched = result.correctedQuery() != null ? result.correctedQuery() : searchTerm;
        return StringUtils.hasLength(searched)
                ? result.withAlsoSearchedAs(abbreviations.alternatives(searched))
                : result;
    }
}
