package org.oagi.score.gateway.http.api.cc_management.controller.payload;

import java.util.List;

/**
 * @param query the search that found nothing
 * @param names the names of the rows that were searched
 */
public record SpellingSuggestionRequest(String query, List<String> names) {
}
