package org.oagi.score.gateway.http.api.abbreviation_management.service;

import org.oagi.score.gateway.http.api.library_management.model.LibraryId;

/**
 * Gives the abbreviations of a library. Each library has its own, and they change over time on their own: they are
 * not tied to the releases of the library, so a dictionary holds every abbreviation that any release has used.
 */
public interface AbbreviationProvider {

    /**
     * The current dictionary of the library; an empty one when the library has no abbreviations.
     */
    AbbreviationDictionary dictionaryOf(LibraryId libraryId, String libraryName);
}
