package org.oagi.score.gateway.http.api.abbreviation_management.service;

import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Gives the abbreviations that are kept in the code, until they are kept in the database. Only the libraries that are
 * listed here have any so far.
 */
@Component
public class ConstantAbbreviationProvider implements AbbreviationProvider {

    private final Map<String, AbbreviationDictionary> dictionariesByLibraryName = Map.of(
            ConnectSpecAbbreviations.LIBRARY_NAME, new EntryAbbreviationDictionary(
                    ConnectSpecAbbreviations.VERSION, ConnectSpecAbbreviations.ENTRIES),
            AdaptStandardAbbreviations.LIBRARY_NAME, new EntryAbbreviationDictionary(
                    AdaptStandardAbbreviations.VERSION, AdaptStandardAbbreviations.ENTRIES));

    @Override
    public AbbreviationDictionary dictionaryOf(LibraryId libraryId, String libraryName) {
        return dictionariesByLibraryName.getOrDefault(libraryName, AbbreviationDictionary.EMPTY);
    }
}
