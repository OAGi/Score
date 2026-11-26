package org.oagi.score.gateway.http.common.filter;

import org.apache.commons.lang3.stream.Streams;
import org.jooq.Condition;
import org.jooq.Field;
import org.oagi.score.gateway.http.api.abbreviation_management.service.AbbreviationDictionary;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.jooq.impl.DSL.and;
import static org.jooq.impl.DSL.inline;
import static org.jooq.impl.DSL.or;
import static org.jooq.impl.DSL.replace;

public class ContainsFilterBuilder {

    public static <T> Predicate<T> contains(String query, Function<T, String> mapper) {
        return contains(query, mapper, true);
    }

    public static <T> Predicate<T> contains(String query, Function<T, String> mapper, boolean ignoreCase) {
        if (!StringUtils.hasLength(query)) {
            return e -> true;
        }
        query = query.trim();
        if (isQuoted(query)) {
            return new ExactMatchContainsFilter<T>(unquote(query), mapper, ignoreCase);
        }
        return new AnyWordContainsFilter<T>(query, mapper, ignoreCase);
    }

    public static boolean isQuoted(String s) {
        if (!StringUtils.hasLength(s)) {
            return false;
        }
        return s.length() > 2 && s.charAt(0) == '"' && s.charAt(s.length() - 1) == '"';
    }

    public static String unquote(String s) {
        if (isQuoted(s)) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    public static List<String> split(String q) {
        return split(q, " ");
    }

    public static List<String> split(String q, String sep) {
        return Arrays.asList(q.split(sep)).stream()
                .collect(Collectors.toList());
    }

    public static Collection<Condition> contains(String s, Field<String> field) {
        String q = s.trim();
        if (isQuoted(q)) {
            return Arrays.asList(field.containsIgnoreCase(unquote(q)));
        } else {
            return split(q).stream()
                    .map(_s -> field.containsIgnoreCase(_s))
                    .collect(Collectors.toList());
        }
    }

    /**
     * Like {@link #contains(String, Field)}, but a word of the query also matches when it differs from the name
     * only in how the words of the name are joined, so that an XML name such as {@code GetBOM} finds
     * {@code Get BOM}. Spaces, {@code _} and {@code -} are ignored on both sides, and the name is also compared
     * with {@code Identifier} abbreviated to {@code ID}, as in XML names. The {@code .} that separates the parts of
     * a DEN is kept, so a match never runs from one part into the next. A plural word of the query also finds the
     * singular, so that {@code Items} finds {@code Item}, and the irregular forms of {@link WordNumbers} find each
     * other, such as {@code People} and {@code Person}. A quoted query is matched as it is written.
     */
    public static Collection<Condition> containsName(String s, Field<String> field) {
        String q = s.trim();
        if (isQuoted(q)) {
            return contains(q, field);
        }
        return split(q).stream()
                .map(word -> containsNameWord(word, field))
                .collect(Collectors.toList());
    }

    /**
     * Like {@link #containsName(String, Field)} for a row that has two names: each word of the query has to be in
     * one of them.
     */
    public static Collection<Condition> containsName(String s, Field<String> field, Field<String> otherField) {
        String q = s.trim();
        if (isQuoted(q)) {
            return contains(q, new Field[]{field, otherField});
        }
        return split(q).stream()
                .map(word -> or(containsNameWord(word, field), containsNameWord(word, otherField)))
                .collect(Collectors.toList());
    }

    /**
     * A regular plural word also matches its singular, which a name with the singular or the plural contains. The
     * other forms from the list of exceptions match only where a word of the name begins.
     */
    private static Condition containsNameWord(String word, Field<String> field) {
        List<Condition> conditions = Stream.concat(
                        Stream.concat(Stream.of(word), WordNumbers.regularSingulars(word).stream())
                                .map(form -> containsNameForm(form, field)),
                        WordNumbers.exceptionForms(word).stream()
                                .map(form -> NameMatchScore.hasWordPrefix(form, field)))
                .collect(Collectors.toList());
        return conditions.size() == 1 ? conditions.get(0) : or(conditions);
    }

    private static Condition containsNameForm(String word, Field<String> field) {
        Condition asWritten = field.containsIgnoreCase(word);
        String compactWord = compact(word);
        // A short word is in the joined words of a name by chance: ASN is in AliasName, from the end of Alias and the
        // start of Name. The words that are typed joined are longer, such as GetBOM.
        if (compactWord.length() < MIN_JOINED_LENGTH) {
            return asWritten;
        }
        return or(asWritten,
                compact(field).containsIgnoreCase(compactWord),
                compactXmlName(field).containsIgnoreCase(compactWord));
    }

    /** The shortest word that is also looked for in the words of a name joined, with the spaces taken out. */
    private static final int MIN_JOINED_LENGTH = 5;

    public static String compact(String s) {
        return s.replaceAll("[ _-]", "");
    }

    public static Field<String> compact(Field<String> field) {
        return replace(replace(replace(field, inline(" "), inline("")),
                inline("_"), inline("")), inline("-"), inline(""));
    }

    /**
     * The {@link #compact(Field)} form of the name with {@code Identifier} abbreviated to {@code ID}.
     */
    public static Field<String> compactXmlName(Field<String> field) {
        // REPLACE is case-sensitive, so the field must not be lower-cased before this.
        return compact(replace(field, inline("Identifier"), inline("ID")));
    }

    /**
     * The conditions of a search of a name that also finds what the abbreviations of the library make of the query,
     * so that {@code bill of material} finds {@code BOM}. Each alternative query is matched by the same rules as the
     * query itself, and a name that is found by any of them is found.
     *
     * @param conditionsOf the conditions of one query, as the list searches by name, e.g. {@code q -> containsName(q, field)}
     */
    public static Collection<Condition> withAlternatives(
            String query, AbbreviationDictionary abbreviations, Function<String, Collection<Condition>> conditionsOf) {

        Collection<Condition> asWritten = conditionsOf.apply(query);
        List<String> alternatives = abbreviations.alternativeQueries(query);
        if (alternatives.isEmpty()) {
            return asWritten;
        }
        List<Condition> any = new ArrayList<>();
        any.add(and(asWritten));
        alternatives.forEach(alternative -> any.add(and(conditionsOf.apply(alternative))));
        return List.of(or(any));
    }

    public static Collection<Condition> contains(String s, Field<String>... fields) {
        String q = s.trim();
        if (isQuoted(q)) {
            return Arrays.asList(
                    or(Streams.of(fields).map(f -> f.containsIgnoreCase(unquote(q))).collect(Collectors.toList()))
            );
        } else {
            return split(q).stream()
                    .map(_s ->
                            or(Streams.of(fields).map(f -> f.containsIgnoreCase(unquote(_s))).collect(Collectors.toList()))
                    )
                    .collect(Collectors.toList());
        }
    }

}
