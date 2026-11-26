package org.oagi.score.gateway.http.common.filter;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NameWordDictionaryTest {

    private static final NameWordDictionary DICTIONARY = new NameWordDictionary(List.of(
            "Identifier. Type",
            "Open_ Identifier. Details",
            "Party. Identifier. Identifier",
            "Party Identification. Details",
            "Part. Details",
            "Pay Amount. Details",
            "Shipment. Details",
            "Item Master. Details",
            "Client. Details",
            "Get BOM. Details",
            "BOM Header. Details",
            "Unit Measure. Details",
            "Person Name. Name",
            "GetBOM. Details",
            "Employee Work Time. Employee Work Time"));

    private static String first(String query) {
        List<String> suggestions = DICTIONARY.suggest(query);
        return suggestions.isEmpty() ? null : suggestions.get(0);
    }

    @Test
    void missingExtraReplacedAndSwappedLettersAreCorrected() {
        assertEquals("Identifier", first("Identifer"));
        assertEquals("Identifier", first("Identifierr"));
        assertEquals("Identifier", first("Idemtifier"));
        assertEquals("Identifier", first("idnetifier"));
        assertEquals("Shipment", first("shipmnet"));
    }

    @Test
    void amongAsCloseWordsTheOneOfMoreNamesComesFirst() {
        assertEquals(List.of("Party", "Part", "Pay"), DICTIONARY.suggest("pary"));
    }

    @Test
    void onlyTheWordsThatNoNameHasAreCorrected() {
        assertEquals("open Identifier", first("open identifer"));
        assertEquals("Open_ Identifier.", first("Open_ Identifer."));
    }

    @Test
    void onlyTheUnknownPartOfJoinedWordsIsCorrected() {
        assertEquals("GetBOMHeader", first("GetBOMHeadr"));
        assertEquals("BOMHeader", first("BOMHeadr"));
        assertEquals("getBOMHeader", first("getBOMHeadr"));
        assertEquals("PartyIdentifier", first("PartyIdentifer"));
        assertEquals("OpenIdentifierDetails", first("OpenIdentiferDetials"));
        assertEquals("Open_Identifier", first("Open_Identifer"));
    }

    @Test
    void partThatIsOnlyInsideJoinedWordsIsCorrected() {
        // "itme" is in "unitmeasure", but no word starts with it.
        assertEquals("ShipmentItem", first("ShipmentItme"));
    }

    @Test
    void correctionStartsWithACapitalWhenTheTypedWordDoes() {
        assertEquals("Shipment", first("Shipmnet"));
        assertEquals("shipment", first("shipmnet").toLowerCase());
    }

    @Test
    void wordThatWasNotMeantToBeTakenApartIsAlsoCorrectedAsOne() {
        assertEquals(true, DICTIONARY.suggest("IdenTifer").contains("Identifier"));
    }

    @Test
    void joinedWordsAreNotSuggestedWhenEveryPartIsKnownOrOneCannotBeCorrected() {
        assertEquals(List.of(), DICTIONARY.suggest("GetHeaderPart"));
        assertEquals(List.of(), DICTIONARY.suggest("GetQwertyuiop"));
        // Without a change of case, there is nothing to take the word apart by.
        assertEquals(List.of(), DICTIONARY.suggest("getbomheadr"));
    }

    @Test
    void wordThatSomeNameContainsIsNotCorrected() {
        // A part of a word, a plural, joined words, and an irregular plural are all found by the search.
        for (String query : List.of("Identif", "lien", "Shipments", "ItemMaster", "PartyID", "People")) {
            assertEquals(List.of(), DICTIONARY.suggest(query), query);
        }
    }

    @Test
    void shortWordIsNotCorrected() {
        assertEquals(List.of(), DICTIONARY.suggest("Pau"));
    }

    @Test
    void twoEditsAreAllowedOnlyInALongWord() {
        assertEquals("Identifier", first("Idntifer"));
        assertEquals(null, first("Shpmet"));
    }

    @Test
    void nothingIsSuggestedUnlessEveryUnknownWordCanBeCorrected() {
        assertEquals(List.of(), DICTIONARY.suggest("identifer qwertyuiop"));
        assertEquals(List.of(), DICTIONARY.suggest("qwerty2"));
    }

    @Test
    void quotedOrEmptyQueryIsNotCorrected() {
        assertEquals(List.of(), DICTIONARY.suggest("\"identifer\""));
        assertEquals(List.of(), DICTIONARY.suggest("  "));
    }

    @Test
    void otherRealWordsAreKeptButNothingIsCorrectedToThem() {
        NameWordDictionary names = new NameWordDictionary(List.of("Procurement Line"));
        NameWordDictionary otherRealWords = new NameWordDictionary(List.of("Lien. Details", "Shipment. Details"));

        assertEquals(List.of(), names.suggest("Lien", otherRealWords));
        assertEquals(List.of(), names.suggest("Shipmnet", otherRealWords));
        assertEquals(List.of("Line"), names.suggest("Lien"));
        assertEquals(List.of("Lien Procurement"), names.suggest("Lien Porcurement", otherRealWords));
    }

    @Test
    void joinedPartThatIsAnotherRealWordIsKept() {
        NameWordDictionary names = new NameWordDictionary(List.of("Procurement Line"));
        NameWordDictionary otherRealWords = new NameWordDictionary(List.of("Lien. Details"));

        assertEquals(List.of("LienProcurement"), names.suggest("LienPorcurement", otherRealWords));
    }

    @Test
    void wordsTypedAsOneOrApartAreCorrectedToAdjacentWordsOfAName() {
        assertEquals("Work Time", first("woktime"));
        assertEquals("Work Time", first("worktiem"));
        assertEquals("Work Time", first("WokTime"));
        assertEquals("Work Time", first("wok time"));
        assertEquals("Employee Work Time", first("employewokrtime"));
    }

    @Test
    void wordsAcrossPunctuationAreNotJoined() {
        assertEquals(List.of(), DICTIONARY.suggest("Timeemployee"));
    }
}
