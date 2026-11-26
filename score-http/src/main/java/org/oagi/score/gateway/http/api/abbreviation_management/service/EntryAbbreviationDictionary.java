package org.oagi.score.gateway.http.api.abbreviation_management.service;

import org.oagi.score.gateway.http.api.abbreviation_management.model.AbbreviationEntry;
import org.oagi.score.gateway.http.api.abbreviation_management.model.AbbreviationEntry.Relation;
import org.oagi.score.gateway.http.api.abbreviation_management.model.RelatedQuery;
import org.oagi.score.gateway.http.api.abbreviation_management.model.RelatedQuery.Type;
import org.oagi.score.gateway.http.common.filter.ContainsFilterBuilder;
import org.oagi.score.gateway.http.common.filter.DamerauLevenshtein;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A dictionary made of a list of entries, whichever place the entries were read from.
 * <p>
 * A phrase of a query is replaced by what it is related to, see {@link Relation}. The phrase is matched as the words of
 * a term, in the singular, so that {@code Bill of Materials} is {@code Bill of Material}; as the words of a term
 * joined, so that {@code wgs 84} is {@code WGS84}; and as the beginning of a term of several words, so that
 * {@code world geodetic system} is the start of {@code World Geodetic System 1984}.
 */
public class EntryAbbreviationDictionary implements AbbreviationDictionary {

    private static final int MAX_ALTERNATIVES = 12;
    private static final int MAX_SIMILAR = 3;
    /**
     * A shorter text is too close to too many expansions, and the one-letter abbreviations are never typed wrong.
     */
    private static final int MIN_SIMILAR_LENGTH = 6;
    private static final int TWO_EDITS_LENGTH = 8;
    /**
     * The words that are joined to make one, such as the {@code 84} of {@code WGS 84}.
     */
    private static final int MAX_JOINED_WORDS = 3;
    private static final Set<String> SMALL_WORDS = Set.of("of", "for", "in", "on", "at", "to", "by", "and", "or", "the", "a", "an");

    private final String version;
    // Each term, as lower-case words in the singular, with what it is related to, as the entries spell it, and how.
    private final Map<List<String>, Map<String, Type>> relatedByTerm;
    private final int maxTermWords;
    // Each spelled-out abbreviation as the letters of its words without the small ones.
    private final Map<String, String> expansionsByLetters;

    public EntryAbbreviationDictionary(String version, Collection<AbbreviationEntry> entries) {
        this.version = version;

        Map<List<String>, Map<String, Type>> related = new LinkedHashMap<>();
        for (AbbreviationEntry e : entries) {
            if (e.relation() == Relation.ABBREVIATION) {
                related.computeIfAbsent(words(e.term()), k -> new LinkedHashMap<>()).putIfAbsent(e.equivalent(), Type.FULL_FORM);
                related.computeIfAbsent(words(e.equivalent()), k -> new LinkedHashMap<>()).putIfAbsent(e.term(), Type.ABBREVIATION);
            }
        }
        List<List<String>> aliasGroups = aliasGroups(entries);
        aliasGroups.forEach(group -> group.forEach(term -> {
            Map<String, Type> others = related.computeIfAbsent(words(term), k -> new LinkedHashMap<>());
            group.stream().filter(other -> !words(other).equals(words(term))).forEach(other -> others.putIfAbsent(other, Type.ALIAS));
        }));
        // What a term is related to, one way, is what its aliases are related to as well; it comes after the other terms.
        Map<List<String>, Set<String>> aboutByTerm = new LinkedHashMap<>();
        for (AbbreviationEntry e : entries) {
            if (e.relation() == Relation.RELATED) {
                aboutByTerm.computeIfAbsent(words(e.term()), k -> new LinkedHashSet<>()).add(e.equivalent());
            }
        }
        aboutByTerm.forEach((term, about) -> {
            List<String> group = aliasGroups.stream().filter(g -> g.stream().anyMatch(t -> words(t).equals(term)))
                    .findFirst().orElse(List.of());
            about.forEach(name -> related.computeIfAbsent(term, k -> new LinkedHashMap<>()).putIfAbsent(name, Type.RELATED));
            group.forEach(t -> about.forEach(name ->
                    related.computeIfAbsent(words(t), k -> new LinkedHashMap<>()).putIfAbsent(name, Type.RELATED)));
        });
        this.relatedByTerm = related;
        this.maxTermWords = related.keySet().stream().mapToInt(List::size).max().orElse(0);
        this.expansionsByLetters = entries.stream().filter(e -> e.relation() == Relation.ABBREVIATION)
                .map(AbbreviationEntry::equivalent).distinct()
                .collect(Collectors.toMap(EntryAbbreviationDictionary::letters, e -> e, (a, b) -> a));
    }

    /**
     * The terms that are aliases of each other, as they are spelled in the entries: an alias of an alias is an alias.
     */
    private static List<List<String>> aliasGroups(Collection<AbbreviationEntry> entries) {
        Map<List<String>, List<String>> groupOf = new HashMap<>();
        List<List<String>> groups = new ArrayList<>();
        for (AbbreviationEntry e : entries) {
            if (e.relation() != Relation.ALIAS) {
                continue;
            }
            List<String> first = groupOf.get(words(e.term()));
            List<String> second = groupOf.get(words(e.equivalent()));
            List<String> group = first != null ? first : second != null ? second : new ArrayList<>();
            if (first == null && second == null) {
                groups.add(group);
            }
            if (first != null && second != null && first != second) {
                // The two groups are one.
                second.forEach(term -> {
                    group.add(term);
                    groupOf.put(words(term), group);
                });
                groups.remove(second);
            }
            for (String term : List.of(e.term(), e.equivalent())) {
                if (!groupOf.containsKey(words(term))) {
                    group.add(term);
                    groupOf.put(words(term), group);
                }
            }
        }
        return groups;
    }

    @Override
    public String version() {
        return version;
    }

    @Override
    public List<RelatedQuery> alternatives(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty() || ContainsFilterBuilder.isQuoted(q)) {
            return List.of();
        }

        String[] words = q.split("\\s+");
        List<String> singular = Arrays.stream(words).map(w -> singular(w.toLowerCase(Locale.ROOT))).toList();
        Map<String, Type> alternatives = new LinkedHashMap<>();
        for (int from = 0; from < words.length && alternatives.size() < MAX_ALTERNATIVES; ++from) {
            // The longest phrase first, so that "Bill of Materials" is not taken for "Bill" and the rest.
            for (int to = Math.min(words.length, from + Math.max(maxTermWords, MAX_JOINED_WORDS)); to > from; --to) {
                Map<String, Type> related = relatedTo(singular.subList(from, to));
                if (!related.isEmpty()) {
                    for (Map.Entry<String, Type> replacement : related.entrySet()) {
                        alternatives.putIfAbsent(replace(words, from, to, replacement.getKey()), replacement.getValue());
                    }
                    break;
                }
            }
        }
        return alternatives.entrySet().stream().limit(MAX_ALTERNATIVES).map(e -> new RelatedQuery(e.getKey(), e.getValue())).toList();
    }

    /**
     * What the words are related to: as they are the words of a term, or the words of a term joined, or the first words
     * of a term of more words.
     */
    private Map<String, Type> relatedTo(List<String> phrase) {
        Map<String, Type> related = relatedByTerm.get(phrase);
        if (related != null) {
            return related;
        }
        if (phrase.size() < 2) {
            return Map.of();
        }
        if (phrase.size() <= MAX_JOINED_WORDS) {
            related = relatedByTerm.get(List.of(String.join("", phrase)));
            if (related != null) {
                return related;
            }
        }
        // A beginning that ends on a small word, such as "unit of", is no beginning of a term.
        if (SMALL_WORDS.contains(phrase.get(phrase.size() - 1))) {
            return Map.of();
        }
        Map<String, Type> beginnings = new LinkedHashMap<>();
        relatedByTerm.entrySet().stream()
                .filter(e -> e.getKey().size() > phrase.size() && e.getKey().subList(0, phrase.size()).equals(phrase))
                .forEach(e -> e.getValue().forEach(beginnings::putIfAbsent));
        return beginnings;
    }

    @Override
    public List<String> similarExpansions(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty() || ContainsFilterBuilder.isQuoted(q)) {
            return List.of();
        }
        String letters = letters(q);
        if (letters.length() < MIN_SIMILAR_LENGTH) {
            return List.of();
        }
        int maxEdits = letters.length() < TWO_EDITS_LENGTH ? 1 : 2;
        List<String> queryWords = words(q);

        record Candidate(String expansion, int edits) {
        }
        return expansionsByLetters.entrySet().stream()
                // What is written as the expansion already is searched as it is.
                .filter(e -> !words(e.getValue()).equals(queryWords))
                .filter(e -> Math.abs(e.getKey().length() - letters.length()) <= maxEdits)
                .map(e -> new Candidate(e.getValue(), DamerauLevenshtein.distance(letters, e.getKey())))
                .filter(c -> c.edits() <= maxEdits)
                .sorted(Comparator.<Candidate>comparingInt(Candidate::edits).thenComparing(Candidate::expansion))
                .limit(MAX_SIMILAR)
                .map(Candidate::expansion)
                .toList();
    }

    /**
     * The letters of the words of a text, in the singular and without the small words.
     */
    private static String letters(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(w -> !w.isEmpty() && !SMALL_WORDS.contains(w))
                .map(EntryAbbreviationDictionary::singular)
                .collect(Collectors.joining());
    }

    private static String replace(String[] words, int from, int to, String replacement) {
        List<String> result = new ArrayList<>(Arrays.asList(words).subList(0, from));
        result.add(replacement);
        result.addAll(Arrays.asList(words).subList(to, words.length));
        return String.join(" ", result);
    }

    private static List<String> words(String text) {
        return Arrays.stream(text.trim().split("\\s+")).map(w -> singular(w.toLowerCase(Locale.ROOT))).toList();
    }

    /**
     * Plural and singular spell out the same abbreviation, as in {@code Bill of Materials}.
     */
    private static String singular(String word) {
        return word.length() > 3 && word.endsWith("s") && !word.endsWith("ss") ? word.substring(0, word.length() - 1) : word;
    }
}
