package org.oagi.score.gateway.http.api.abbreviation_management.model;

/**
 * A search that means the same as another, or is about the same, and how it is related to it.
 *
 * @param query the search, such as {@code BOM header} for {@code bill of material header}
 * @param type  how the search is related to the one that it is made from
 */
public record RelatedQuery(String query, Type type) {

    public enum Type {
        /** An abbreviation of the phrase that was searched, such as {@code BOM} for {@code Bill of Material}. */
        ABBREVIATION,
        /** What the abbreviation that was searched stands for, such as {@code Bill of Material} for {@code BOM}. */
        FULL_FORM,
        /** A term that means the same as the one that was searched, in the field of the library. */
        ALIAS,
        /** A name of the components that the term is about, see {@link AbbreviationEntry.Relation#RELATED}. */
        RELATED
    }
}
