package org.oagi.score.gateway.http.api.abbreviation_management.model;

import java.util.Arrays;
import java.util.List;

/**
 * Two terms of a library that mean the same in its field, and how they are related.
 *
 * @param term       an abbreviation, or one of the terms of an alias
 * @param equivalent what the abbreviation stands for, or another term of the alias
 * @param relation   how the two are related
 */
public record AbbreviationEntry(String term, String equivalent, Relation relation) {

    public enum Relation {
        /**
         * {@code term} is the short form of {@code equivalent}, such as {@code BOM} and {@code Bill of Material}. An
         * abbreviation can stand for several things, which do not mean the same as each other.
         */
        ABBREVIATION,
        /**
         * The two terms are the same thing in the field of the library, such as {@code EPSG} and {@code WGS 84} in
         * agriculture. Whatever is an alias of one is an alias of the other: the aliases of a term make up one group.
         */
        ALIAS,
        /**
         * {@code equivalent} is what the library names the things that {@code term} is about, such as the components
         * that the definitions say are in {@code WGS 84}: {@code Well Known Text}. It is one way: a search for the term
         * includes the other, and a search for the other does not include the term. The aliases of the term are related
         * to the same.
         */
        RELATED
    }

    /** Each of the terms is about each of the names, one way: see {@link Relation#RELATED}. */
    public static List<AbbreviationEntry> related(List<String> terms, String... names) {
        return terms.stream().flatMap(term -> Arrays.stream(names)
                .map(name -> new AbbreviationEntry(term, name, Relation.RELATED))).toList();
    }

    /** An abbreviation and what it stands for. */
    public AbbreviationEntry(String abbreviation, String expansion) {
        this(abbreviation, expansion, Relation.ABBREVIATION);
    }
}
