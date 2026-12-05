package org.oagi.score.gateway.http.common.filter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DamerauLevenshteinTest {

    @Test
    void insertionRemovalAndReplacementAreOneEditEach() {
        assertEquals(1, DamerauLevenshtein.distance("identifer", "identifier"));
        assertEquals(1, DamerauLevenshtein.distance("ammount", "amount"));
        assertEquals(1, DamerauLevenshtein.distance("idemtifier", "identifier"));
        assertEquals(2, DamerauLevenshtein.distance("shpmet", "shipment"));
    }

    @Test
    void swappedNeighborsAreOneEdit() {
        assertEquals(1, DamerauLevenshtein.distance("shipmnet", "shipment"));
        assertEquals(1, DamerauLevenshtein.distance("invocie", "invoice"));
        assertEquals(1, DamerauLevenshtein.distance("ab", "ba"));
    }

    @Test
    void swappedLettersAreNotEditedAgain() {
        assertEquals(3, DamerauLevenshtein.distance("ca", "abc"));
    }

    @Test
    void distanceFromAnEmptyWordIsTheLength() {
        assertEquals(0, DamerauLevenshtein.distance("", ""));
        assertEquals(4, DamerauLevenshtein.distance("", "code"));
        assertEquals(4, DamerauLevenshtein.distance("code", ""));
    }
}
