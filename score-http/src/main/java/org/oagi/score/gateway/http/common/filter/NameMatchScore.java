package org.oagi.score.gateway.http.common.filter;

import org.jooq.Condition;
import org.jooq.Field;
import org.jooq.SortField;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.jooq.impl.DSL.and;
import static org.jooq.impl.DSL.concat;
import static org.jooq.impl.DSL.falseCondition;
import static org.jooq.impl.DSL.function;
import static org.jooq.impl.DSL.greatest;
import static org.jooq.impl.DSL.inline;
import static org.jooq.impl.DSL.length;
import static org.jooq.impl.DSL.lower;
import static org.jooq.impl.DSL.nullif;
import static org.jooq.impl.DSL.or;
import static org.jooq.impl.DSL.replace;
import static org.jooq.impl.DSL.trim;
import static org.jooq.impl.DSL.when;
import static org.springframework.util.StringUtils.hasText;

/**
 * How well a row matches an unquoted query, for ordering the matches. The rows are compared by {@link #matchType},
 * then {@link #nameWordCount}, then {@link #nameLength}, then {@link #textLength}; a smaller value is a better match
 * in each of them. The two values about the name count only when the {@link MatchType} is ordered by the name.
 * <p>
 * {@code ID} and {@code Identifier} count as the same word, and so do the singular and the plural of a word.
 *
 * @param matchType     the rank of the {@link MatchType} of the row
 * @param nameWordCount the number of words of the name of the component
 * @param nameLength    the length of the name of the component
 * @param textLength    the length of the searched text, such as a DEN
 */
public record NameMatchScore(Field<Integer> matchType,
                             Field<Integer> nameWordCount,
                             Field<Integer> nameLength,
                             Field<Integer> textLength) {

    /**
     * How the query matches a row, from the best to the worst. A row has the first type that applies to it.
     * The "name" is the name of the component, and the "text" is what is searched, such as a DEN.
     */
    public enum MatchType {
        /** The whole text is the query. */
        TEXT_EQUALS,
        /** The name is the query. */
        NAME_EQUALS,
        /** The name is the query, except that its last word is singular where the query is plural, or the reverse. */
        NAME_EQUALS_IN_OTHER_NUMBER,
        /** The name starts with the words of the query. */
        NAME_STARTS_WITH,
        /** Every word of the query is a whole word of the name. */
        NAME_HAS_WORDS,
        /** Every word of the query begins a word of the name. */
        NAME_HAS_WORD_PREFIXES,
        /** Every word of the query is a whole word of the text. */
        TEXT_HAS_WORDS,
        /** Every word of the query begins a word of the text. */
        TEXT_HAS_WORD_PREFIXES,
        /** The text has every word of the query as it is written, even inside another word. */
        TEXT_CONTAINS,
        /**
         * The text matches only when separators are ignored, {@code Identifier} is written {@code ID}, or a plural is
         * read as its singular.
         */
        COMPACT_ONLY;

        /**
         * The smaller the rank, the better the match.
         */
        public int rank() {
            return ordinal();
        }

        /**
         * The worst type whose rows are ordered by their names. The match of a worse type may not be in the name,
         * so the name must not order those rows.
         */
        private static final MatchType LAST_ORDERED_BY_NAME = NAME_HAS_WORD_PREFIXES;
    }

    // The weights put each value in its own digits of the score. Every value is below 1,000 (the searched columns
    // hold at most 351 characters), so a value never changes the order that a heavier one decides.
    private static final long NAME_LENGTH_WEIGHT = 1_000L;
    private static final long NAME_WORD_COUNT_WEIGHT = 1_000_000L;
    private static final long MATCH_TYPE_WEIGHT = 1_000_000_000L;

    /**
     * Scores a row. The types up to {@link MatchType#NAME_STARTS_WITH} also apply to words that are joined as in XML
     * names, such as {@code GetBOM}.
     *
     * @param query the unquoted query
     * @param text  the text that is searched, such as a DEN
     * @param name  the name of the component, which is {@code text} itself when names are searched
     */
    public static NameMatchScore of(String query, Field<String> text, Field<String> name) {
        Field<String> trimmedName = trim(name);
        Field<Integer> nameWordCount = length(trimmedName)
                .minus(length(replace(trimmedName, inline(" "), inline(""))))
                .plus(inline(1));
        return new NameMatchScore(matchTypeOf(query.trim(), text, name),
                nameWordCount, length(name), length(text));
    }

    /** Below every score of a match, for a text that does not match. */
    private static final long NO_MATCH_SCORE = -10_000_000_000L;

    /**
     * The score of a row that can also be found by another name of its own, such as the display name of a BIE: the
     * better of the score of the text and the score of the other name. Only what matches the query counts, so that a
     * short value that does not match cannot move the row up.
     *
     * @param otherName a name that the row may not have; it is null or empty then
     */
    public static Field<Long> bestOf(String query, Field<String> text, Field<String> name, Field<String> otherName) {
        Field<String> presentOtherName = nullif(otherName, inline(""));
        return greatest(scoreIfMatched(query, text, name),
                scoreIfMatched(query, presentOtherName, presentOtherName));
    }

    private static Field<Long> scoreIfMatched(String query, Field<String> text, Field<String> name) {
        return when(and(ContainsFilterBuilder.containsName(query, text)), of(query, text, name).toField())
                .otherwise(inline(NO_MATCH_SCORE));
    }

    // Where one word ends and the next begins in names such as "GenderCode" and "ISO3AlphaCurrencyCode": before a
    // capital that follows a small letter or a digit, and before the last capital of an abbreviation that a word follows.
    private static final String[] WORD_BOUNDARIES = {"([a-z0-9])([A-Z])", "([A-Z])([A-Z][a-z])"};

    /**
     * Scores a row of names that are written without spaces, such as the names of code lists: the words of the name
     * and of the query are told apart by their capitals, so that {@code Code} is a whole word of
     * {@code oacl_GenderCode}.
     *
     * @param query the unquoted query
     * @param name  the name that is searched
     */
    public static NameMatchScore ofJoinedWords(String query, Field<String> name) {
        Field<String> spacedName = splitJoinedWords(name);
        return of(splitJoinedWords(query), spacedName, spacedName);
    }

    /**
     * The order of a search of a list that the user has not sorted by a column: the closest names first, as
     * {@link #ofJoinedWords} scores them, and then by name. It is empty for no search, and for a quoted query,
     * which is matched as it is written and has no score.
     */
    public static List<SortField<?>> relevanceOrder(String query, Field<String> name) {
        if (!hasText(query) || ContainsFilterBuilder.isQuoted(query.trim())) {
            return List.of();
        }
        return List.of(ofJoinedWords(query.trim(), name).toField().desc(), name.asc());
    }

    static String splitJoinedWords(String s) {
        for (String boundary : WORD_BOUNDARIES) {
            s = s.replaceAll(boundary, "$1 $2");
        }
        return s;
    }

    private static Field<String> splitJoinedWords(Field<String> field) {
        for (String boundary : WORD_BOUNDARIES) {
            // "(?-i)": the collation of the column would otherwise make the pattern ignore the case.
            field = function("regexp_replace", String.class, field, inline("(?-i)" + boundary), inline("\\1 \\2"));
        }
        return field;
    }

    /**
     * The values combined into one number, the higher the better, so that the rows can be sorted by one column.
     */
    public Field<Long> toField() {
        Field<Long> nameOrder = when(matchType.le(inline(MatchType.LAST_ORDERED_BY_NAME.rank())),
                nameWordCount.cast(Long.class).mul(inline(NAME_WORD_COUNT_WEIGHT))
                        .plus(nameLength.mul(inline(NAME_LENGTH_WEIGHT))))
                .otherwise(inline(0L));
        // Negated, because a smaller value is a better match.
        return inline(0L).minus(matchType.cast(Long.class).mul(inline(MATCH_TYPE_WEIGHT))
                .plus(nameOrder)
                .plus(textLength));
    }

    private static Field<Integer> matchTypeOf(String query, Field<String> text, Field<String> name) {
        List<String> words = queryWords(query);
        List<String> phrases = phrases(words);
        String wordPhrase = phrases.get(0);
        // A query of joined words is a single word here, so its other forms are the forms of its last joined word.
        List<String> otherForms = WordNumbers.forms(ContainsFilterBuilder.compact(query)).stream().skip(1).toList();

        Condition textEquals = or(equalsCompact(query, text), wordKeys(text).eq(wordPhrase));
        Condition nameEquals = or(equalsCompact(query, name), wordKeys(name).eq(wordPhrase));
        Condition nameEqualsInOtherNumber = or(Stream.concat(
                        phrases.stream().skip(1).map(phrase -> wordKeys(name).eq(phrase)),
                        otherForms.stream().map(form -> equalsCompact(form, name)))
                .collect(Collectors.toList()));
        Condition nameStartsWith = or(Stream.concat(
                        phrases.stream().map(phrase -> wordKeys(name).startsWith(phrase)),
                        Stream.of(startsWithJoinedWords(query, name)))
                .collect(Collectors.toList()));

        return when(textEquals, rankOf(MatchType.TEXT_EQUALS))
                .when(nameEquals, rankOf(MatchType.NAME_EQUALS))
                .when(nameEqualsInOtherNumber, rankOf(MatchType.NAME_EQUALS_IN_OTHER_NUMBER))
                .when(nameStartsWith, rankOf(MatchType.NAME_STARTS_WITH))
                .when(hasWholeWords(words, name), rankOf(MatchType.NAME_HAS_WORDS))
                .when(hasWordPrefixes(words, name), rankOf(MatchType.NAME_HAS_WORD_PREFIXES))
                .when(hasWholeWords(words, text), rankOf(MatchType.TEXT_HAS_WORDS))
                .when(hasWordPrefixes(words, text), rankOf(MatchType.TEXT_HAS_WORD_PREFIXES))
                .when(and(ContainsFilterBuilder.contains(query, text)), rankOf(MatchType.TEXT_CONTAINS))
                .otherwise(rankOf(MatchType.COMPACT_ONLY));
    }

    private static Field<Integer> rankOf(MatchType matchType) {
        return inline(matchType.rank());
    }

    private static Condition equalsCompact(String query, Field<String> field) {
        return or(ContainsFilterBuilder.compact(field).equalIgnoreCase(ContainsFilterBuilder.compact(query)),
                ContainsFilterBuilder.compactXmlName(field)
                        .equalIgnoreCase(ContainsFilterBuilder.compact(query.replace("Identifier", "ID"))));
    }

    /**
     * Whether the query is the first words of the name written together, such as {@code GetBOM} for
     * {@code Get BOM Data Area}.
     */
    private static Condition startsWithJoinedWords(String query, Field<String> name) {
        String compactQuery = ContainsFilterBuilder.compact(query).toLowerCase(Locale.ROOT);
        if (compactQuery.isEmpty()) {
            return falseCondition();
        }
        // Separators may stand between any two characters, and the match must end where a word of the name ends.
        String pattern = compactQuery.codePoints()
                .mapToObj(c -> (Character.isLetterOrDigit(c) ? "" : "\\") + Character.toString(c))
                .collect(Collectors.joining("[ _-]*", "^", "($|[ _-])"));
        return or(lower(name).likeRegex(pattern),
                lower(replace(name, inline("Identifier"), inline("ID"))).likeRegex(pattern));
    }

    private static Condition hasWholeWords(List<String> words, Field<String> field) {
        Field<String> keys = wordKeys(field);
        return and(words.stream()
                .map(word -> or(WordNumbers.forms(wordKey(word)).stream()
                        .map(form -> keys.contains(" " + form + " "))
                        .collect(Collectors.toList())))
                .collect(Collectors.toList()));
    }

    /**
     * The words of the query as {@link #wordKeys} writes them, first as the query has them and then with the other
     * forms of the last word, which is the word that a name puts in the plural.
     */
    private static List<String> phrases(List<String> words) {
        if (words.isEmpty()) {
            return List.of("  ");
        }
        List<String> keys = words.stream().map(NameMatchScore::wordKey).collect(Collectors.toList());
        String head = keys.subList(0, keys.size() - 1).stream().map(key -> key + " ").collect(Collectors.joining());
        return WordNumbers.forms(keys.get(keys.size() - 1)).stream()
                .map(form -> " " + head + form + " ")
                .collect(Collectors.toList());
    }

    private static Condition hasWordPrefixes(List<String> words, Field<String> field) {
        return and(words.stream()
                .map(word -> hasWordPrefix(word, field))
                .collect(Collectors.toList()));
    }

    /**
     * Whether a word of the field begins with the given word, which is in lower case.
     */
    static Condition hasWordPrefix(String word, Field<String> field) {
        return spacedWords(field).contains(" " + word);
    }

    private static List<String> queryWords(String query) {
        return Arrays.stream(query.toLowerCase(Locale.ROOT).split("[ ._-]+"))
                .filter(word -> !word.isEmpty())
                .collect(Collectors.toList());
    }

    private static String wordKey(String word) {
        return switch (word) {
            case "identifier" -> "id";
            case "identifiers" -> "ids";
            default -> word;
        };
    }

    /**
     * The words of the field in lower case, with one space before and after each word.
     */
    private static Field<String> spacedWords(Field<String> field) {
        Field<String> spaced = replace(replace(replace(lower(field), inline("."), inline(" ")),
                inline("_"), inline(" ")), inline("-"), inline(" "));
        // A DEN separates its parts with ". ", which leaves two spaces.
        return concat(inline(" "), replace(spaced, inline("  "), inline(" ")), inline(" "));
    }

    private static Field<String> wordKeys(Field<String> field) {
        // Replaced twice, because two such words in a row share the space between them.
        Field<String> singular = replace(replace(spacedWords(field), inline(" identifier "), inline(" id ")),
                inline(" identifier "), inline(" id "));
        return replace(replace(singular, inline(" identifiers "), inline(" ids ")),
                inline(" identifiers "), inline(" ids "));
    }
}
