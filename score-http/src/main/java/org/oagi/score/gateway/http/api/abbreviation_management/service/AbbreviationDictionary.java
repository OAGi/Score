package org.oagi.score.gateway.http.api.abbreviation_management.service;

import org.oagi.score.gateway.http.api.abbreviation_management.model.RelatedQuery;

import java.util.List;

/**
 * The abbreviations of one library, as the searches of names use them. Where the abbreviations come from, and how
 * they are versioned, is up to the {@link AbbreviationProvider} that gave the dictionary.
 */
public interface AbbreviationDictionary {

    AbbreviationDictionary EMPTY = new AbbreviationDictionary() {
        @Override
        public List<RelatedQuery> alternatives(String query) {
            return List.of();
        }

        @Override
        public List<String> similarExpansions(String query) {
            return List.of();
        }

        @Override
        public String version() {
            return "";
        }
    };

    /**
     * The searches that mean the same as the query, each with one abbreviation of it spelled out or one phrase of it
     * abbreviated: {@code BOM header} gives {@code Bill of Material header}, and {@code bill of materials} gives
     * {@code BOM}. The query itself is not among them, and there are none for a quoted query, which is matched as it
     * is written. Each is told with how it is related to the query.
     */
    List<RelatedQuery> alternatives(String query);

    /**
     * The searches of {@link #alternatives(String)}, without how they are related.
     */
    default List<String> alternativeQueries(String query) {
        return alternatives(query).stream().map(RelatedQuery::query).toList();
    }

    /**
     * The spelled-out abbreviations that a query that found nothing is close to, the closest first: {@code bil material}
     * gives {@code Bill of Material}. The small words and the spaces do not count, and a plural is the same as the
     * singular, so a query that leaves out an {@code of}, or has a letter wrong, is still close.
     */
    List<String> similarExpansions(String query);

    /**
     * Which state of the abbreviations this dictionary has. It changes whenever they do.
     */
    String version();
}
