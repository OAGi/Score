package org.oagi.score.gateway.http.api.abbreviation_management.service;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.abbreviation_management.model.RelatedQuery;
import org.oagi.score.gateway.http.api.abbreviation_management.model.RelatedQuery.Type;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntryAbbreviationDictionaryTest {

    /** The abbreviations alone, without the components that the library relates them to. */
    private static final AbbreviationDictionary DICTIONARY = new EntryAbbreviationDictionary(
            ConnectSpecAbbreviations.VERSION, ConnectSpecAbbreviations.TERMS);
    private static final AbbreviationDictionary CONNECT_SPEC = new EntryAbbreviationDictionary(
            ConnectSpecAbbreviations.VERSION, ConnectSpecAbbreviations.ENTRIES);

    @Test
    void aPhraseIsAbbreviatedAndAnAbbreviationIsSpelledOut() {
        assertEquals(List.of("BOM"), DICTIONARY.alternativeQueries("bill of material"));
        assertEquals(List.of("BOM"), DICTIONARY.alternativeQueries("Bill of Materials"));
        assertEquals(List.of("Bill of Material"), DICTIONARY.alternativeQueries("BOM"));
        assertEquals(List.of("Bill of Material header"), DICTIONARY.alternativeQueries("bom header"));
        assertEquals(List.of("Unit of Measure"), DICTIONARY.alternativeQueries("uom"));
    }

    @Test
    void anAbbreviationWithSeveralExpansionsGivesAnAlternativeForEach() {
        assertEquals(List.of("Work in Progress", "Work in Process"), DICTIONARY.alternativeQueries("WIP"));
        assertEquals(List.of("WIP"), DICTIONARY.alternativeQueries("work in process"));
    }

    @Test
    void everySpellingOfAnAbbreviationIsAnAlternative() {
        assertEquals(List.of("Uniform Code Council", "Uniform Commercial Code"), DICTIONARY.alternativeQueries("UCC"));
        assertEquals(List.of("UCC"), DICTIONARY.alternativeQueries("uniform commercial code"));
        assertEquals(List.of("National Motor Freight Carriers", "National Motor Freight Classification"),
                DICTIONARY.alternativeQueries("NMFC"));
    }

    @Test
    void aQueryCloseToAnExpansionIsSuggestedItsSpelling() {
        assertEquals(List.of("Bill of Material"), DICTIONARY.similarExpansions("bil of meterial"));
        assertEquals(List.of("Bill of Material"), DICTIONARY.similarExpansions("bil material"));
        assertEquals(List.of("Bill of Material"), DICTIONARY.similarExpansions("bill materials"));
        assertEquals(List.of("Unit of Measure"), DICTIONARY.similarExpansions("unit measure"));
    }

    @Test
    void noExpansionIsSuggestedForAQueryThatIsOneOrIsFarFromAll() {
        assertEquals(List.of(), DICTIONARY.similarExpansions("bill of material"));
        assertEquals(List.of(), DICTIONARY.similarExpansions("invoice header"));
        assertEquals(List.of(), DICTIONARY.similarExpansions("bil"));
        assertEquals(List.of(), DICTIONARY.similarExpansions("\"bil material\""));
        assertEquals(List.of(), AbbreviationDictionary.EMPTY.similarExpansions("bil material"));
    }

    @Test
    void aliasesOfTheFieldMeanTheSameWhicheverWayTheyAreWritten() {
        AbbreviationDictionary adapt = new ConstantAbbreviationProvider()
                .dictionaryOf(new LibraryId(BigInteger.valueOf(4)), "ADAPT Standard");
        List<String> everyOther = List.of("WGS84", "WGS 84", "WGS", "World Geodetic System", "World Geodetic System 1984",
                "EPSG", "EPSG:4326", "EPSG 4326");

        for (String written : everyOther) {
            List<String> alternatives = adapt.alternativeQueries(written);
            // Every other term of the group, and the whole name of the abbreviation EPSG, which is no alias.
            assertTrue(alternatives.containsAll(everyOther.stream().filter(t -> !t.equalsIgnoreCase(written)).toList()),
                    written + " -> " + alternatives);
        }
        assertTrue(adapt.alternativeQueries("EPSG").contains("European Petroleum Survey Group"));
        assertTrue(!adapt.alternativeQueries("WGS").contains("European Petroleum Survey Group"));
    }

    @Test
    void aTermIsRelatedOneWayToWhatTheLibraryNamesItsThingsBy() {
        AbbreviationDictionary adapt = new ConstantAbbreviationProvider()
                .dictionaryOf(new LibraryId(BigInteger.valueOf(4)), "ADAPT Standard");

        // The definitions say WGS84 and EPSG 4326 for the Well Known Text and the geometries; the names do not.
        for (String written : List.of("EPSG", "WGS", "WGS 84", "epsg:4326", "World Geodetic System")) {
            List<String> alternatives = adapt.alternativeQueries(written);
            assertTrue(alternatives.containsAll(List.of("Well Known Text", "Geometry")), written + " -> " + alternatives);
        }
        assertTrue(adapt.alternativeQueries("UTC").containsAll(List.of("Date Time", "Time Zone")));
        assertTrue(adapt.alternativeQueries("Coordinated Universal Time").contains("UTC"));
        assertTrue(adapt.alternativeQueries("GNSS").containsAll(List.of("Survey Time", "Vertical Accuracy")));
        assertTrue(adapt.alternativeQueries("ISO").containsAll(List.of("Language Code", "Country Code")));
        assertTrue(adapt.alternativeQueries("url").contains("Spatial Records File"));
        assertTrue(adapt.alternativeQueries("MIME").contains("Binary Object"));
        assertTrue(adapt.alternativeQueries("uom").containsAll(List.of("Quantity", "Depths")));
        assertTrue(adapt.alternativeQueries("Rx").contains("Radial Extent"));
        // One way: a component is not searched as the term it is about.
        assertEquals(List.of("WKT"), adapt.alternativeQueries("well known text"));
        assertEquals(List.of(), adapt.alternativeQueries("geometry"));
        assertEquals(List.of(), adapt.alternativeQueries("date time"));
        assertEquals(List.of(), adapt.alternativeQueries("spatial records file"));
    }

    @Test
    void aConnectSpecAbbreviationIsRelatedToTheComponentsOfItsDefinitions() {
        assertTrue(CONNECT_SPEC.alternativeQueries("bom").containsAll(List.of("Bill of Material", "Part List", "Item Master")));
        assertTrue(CONNECT_SPEC.alternativeQueries("Unit of Measure").containsAll(List.of("UOM", "Code List", "Packaging")));
        assertTrue(CONNECT_SPEC.alternativeQueries("PLSS").contains("Township"));
        assertTrue(CONNECT_SPEC.alternativeQueries("work in process").containsAll(List.of("WIP", "Sequence Schedule")));
        // The abbreviations that the definition of the UUID spells out all lead to it.
        for (String written : List.of("DCE", "OSF", "RPC", "IETF", "open software foundation")) {
            assertTrue(CONNECT_SPEC.alternativeQueries(written).contains("UUID"), written);
        }
        // Each meaning of UCC is about its own components.
        assertTrue(CONNECT_SPEC.alternativeQueries("Uniform Commercial Code").contains("Incoterms Code"));
        assertTrue(!CONNECT_SPEC.alternativeQueries("Uniform Commercial Code").contains("Tracking Identifier"));
        assertTrue(CONNECT_SPEC.alternativeQueries("Uniform Code Council").contains("Tracking Identifier"));
        assertTrue(CONNECT_SPEC.alternativeQueries("UCC").containsAll(List.of("Incoterms Code", "Tracking Identifier")));
        // One way, and nothing for the abbreviations that are in nearly every component.
        assertEquals(List.of(), CONNECT_SPEC.alternativeQueries("part list"));
        assertEquals(List.of("Business Object Document"), CONNECT_SPEC.alternativeQueries("BOD"));
    }

    @Test
    void everyAlternativeSaysHowItIsRelatedToTheQuery() {
        AbbreviationDictionary adapt = new ConstantAbbreviationProvider()
                .dictionaryOf(new LibraryId(BigInteger.valueOf(4)), "ADAPT Standard");

        assertEquals(List.of(new RelatedQuery("BOM", Type.ABBREVIATION)), DICTIONARY.alternatives("bill of material"));
        assertEquals(List.of(new RelatedQuery("Bill of Material", Type.FULL_FORM)), DICTIONARY.alternatives("BOM"));

        List<RelatedQuery> epsg = adapt.alternatives("EPSG");
        assertEquals(new RelatedQuery("European Petroleum Survey Group", Type.FULL_FORM), epsg.get(0));
        assertTrue(epsg.contains(new RelatedQuery("WGS 84", Type.ALIAS)), epsg.toString());
        assertTrue(epsg.contains(new RelatedQuery("Well Known Text", Type.RELATED)), epsg.toString());
        // The types come in the order of the closeness: spelled out, the same, and about.
        assertEquals(List.of(Type.FULL_FORM, Type.ALIAS, Type.RELATED),
                epsg.stream().map(RelatedQuery::type).distinct().toList());
    }

    @Test
    void wordsAreMatchedJoinedAndAsTheBeginningOfATerm() {
        AbbreviationDictionary adapt = new ConstantAbbreviationProvider()
                .dictionaryOf(new LibraryId(BigInteger.valueOf(4)), "ADAPT Standard");

        // Joined: "wgs 84" is "wgs84", and its words are replaced in the query.
        assertTrue(adapt.alternativeQueries("wgs 84 position").contains("EPSG:4326 position"));
        // The beginning of a term of several words.
        assertEquals(List.of("WBS"), DICTIONARY.alternativeQueries("work breakdown"));
        // A beginning that ends on a small word, or a single word, is no beginning of a term.
        assertEquals(List.of(), DICTIONARY.alternativeQueries("unit of"));
        assertEquals(List.of(), DICTIONARY.alternativeQueries("unit"));
    }

    @Test
    void anAbbreviationWithSeveralMeaningsDoesNotMakeThemAliasesOfEachOther() {
        // UCC stands for two things; neither of them is searched for when the other is.
        assertEquals(List.of("UCC"), DICTIONARY.alternativeQueries("Uniform Commercial Code"));
        assertEquals(List.of("UCC"), DICTIONARY.alternativeQueries("Uniform Code Council"));
        assertEquals(List.of("Uniform Code Council", "Uniform Commercial Code"), DICTIONARY.alternativeQueries("UCC"));
    }

    @Test
    void nothingIsChangedWhenNothingIsAbbreviatedOrTheQueryIsQuoted() {
        assertEquals(List.of(), DICTIONARY.alternativeQueries("Invoice Header"));
        assertEquals(List.of(), DICTIONARY.alternativeQueries("\"bill of material\""));
        assertEquals(List.of(), DICTIONARY.alternativeQueries("  "));
        assertEquals(List.of(), AbbreviationDictionary.EMPTY.alternativeQueries("BOM"));
    }

    @Test
    void onlyTheLibraryThatHasAbbreviationsGetsThem() {
        ConstantAbbreviationProvider provider = new ConstantAbbreviationProvider();

        assertEquals("BOM", provider.dictionaryOf(new LibraryId(BigInteger.valueOf(3)), "connectSpec")
                .alternativeQueries("bill of material").get(0));
        assertSame(AbbreviationDictionary.EMPTY,
                provider.dictionaryOf(new LibraryId(BigInteger.valueOf(1)), "CCTS Data Type Catalogue v3"));
    }

    @Test
    void everyLibraryHasItsOwnAbbreviations() {
        ConstantAbbreviationProvider provider = new ConstantAbbreviationProvider();
        AbbreviationDictionary adapt = provider.dictionaryOf(new LibraryId(BigInteger.valueOf(4)), "ADAPT Standard");

        assertEquals(List.of("WKT"), adapt.alternativeQueries("well known text"));
        // The spelled-out terms come first, then the components that the term is about.
        assertEquals("Global Navigation Satellite System", adapt.alternativeQueries("GNSS receiver").get(0)
                .replace(" receiver", ""));
        assertEquals("Unit of Measure", adapt.alternativeQueries("uom").get(0));
        assertEquals("Variable Rate Application", adapt.alternativeQueries("VRA").get(0));
        // The plural of the glossary spells out the same abbreviation.
        assertEquals("GNSS", adapt.alternativeQueries("global navigation satellite systems").get(0));
        assertEquals("Rx", adapt.alternativeQueries("prescription").get(0));
        assertEquals("contact Info", adapt.alternativeQueries("contact information").get(0));
        assertEquals("Prescription radial lookup", adapt.alternativeQueries("rx radial lookup").get(0));
        // The abbreviations of one library are not those of another.
        assertEquals(List.of(), adapt.alternativeQueries("bill of material"));
        assertEquals(List.of(), provider.dictionaryOf(new LibraryId(BigInteger.valueOf(3)), "connectSpec")
                .alternativeQueries("well known text"));
    }
}
