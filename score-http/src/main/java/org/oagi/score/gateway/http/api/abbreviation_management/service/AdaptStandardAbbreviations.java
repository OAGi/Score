package org.oagi.score.gateway.http.api.abbreviation_management.service;

import org.oagi.score.gateway.http.api.abbreviation_management.model.AbbreviationEntry;

import static org.oagi.score.gateway.http.api.abbreviation_management.model.AbbreviationEntry.related;

import java.util.List;
import java.util.stream.Stream;

/**
 * The abbreviations of the ADAPT Standard library, read from the names and the definitions of the components, the data
 * types and the code lists of its releases Working and 2.0.0 and kept as a list until they are kept in the database.
 * Most names of the library are written out, so the abbreviations are few: only those that a name or a definition
 * uses are here.
 */
final class AdaptStandardAbbreviations {

    /**
     * The name that identifies the library: its id is given by each database, so it is not the same in every one.
     */
    static final String LIBRARY_NAME = "ADAPT Standard";

    static final String VERSION = "1";

    static final List<AbbreviationEntry> TERMS = List.of(
            // Spelled out by the definitions, next to the abbreviation or in the names it stands for.
            entry("MIME", "Multipurpose Internet Mail Extensions"),
            // The names write the short form, and the definitions the whole word: "Rx Radial Lookup" is "a list of rates
            // for an individual Radial Prescription sector", and "Contact Info" is "Contact information".
            entry("Info", "Information"),
            entry("Rx", "Prescription"),
            entry("UOM", "Unit of Measure"),
            entry("WKT", "Well Known Text"),
            // Used in the names, but spelled out nowhere in the library: the usual words of the abbreviation. The
            // AgGateway list of frequently used abbreviations gives ISO and UOM the same words, and a search for
            // agriculture finds GNSS as "Global Navigation Satellite Systems".
            entry("GNSS", "Global Navigation Satellite System"),
            entry("ISO", "International Organization for Standardization"),
            entry("URL", "Uniform Resource Locator"),
            entry("UTC", "Coordinated Universal Time"),
            // Used in the definitions, spelled out by the references of the field: the AgGateway Agriculture Glossary
            // uses WGS84 and "variable rate (VRA) application" for the records of an application, and EPSG:4326 is
            // the code of WGS 84 in the EPSG Geodetic Parameter Dataset, which began as the data of the European
            // Petroleum Survey Group.
            entry("EPSG", "European Petroleum Survey Group"),
            entry("VRA", "Variable Rate Application"),
            // The positions of the field are WGS 84, so in this library every one of these means the same, whichever
            // way it is written: EPSG:4326 is the code of WGS 84, and the data says EPSG where it means that code.
            alias("WGS84", "WGS 84"),
            alias("WGS84", "WGS"),
            alias("WGS84", "World Geodetic System"),
            alias("WGS84", "World Geodetic System 1984"),
            alias("WGS84", "EPSG"),
            alias("WGS84", "EPSG:4326"),
            alias("WGS84", "EPSG 4326"));


    /**
     * What the definitions say of a term, where the names of the components do not: the components that a definition
     * names the term in, taken from the definitions of the releases Working and 2.0.0. A search for the term includes
     * their names, whichever way the term is written.
     */
    private static final List<AbbreviationEntry> ABOUT = Stream.of(
                    // The definitions say that their data is in WGS84 (EPSG 4326), and none of their names do: the Well
                    // Known Text data types and components (Point, Line String, Geometry, Boundary Geometry...), and the
                    // Geometry that the High Definition Source Layer of a boundary is a layer of.
                    related(List.of("WGS84"), "Well Known Text", "Geometry", "High Definition Source Layer"),
                    // The character set of a binary object depends on its MIME type.
                    related(List.of("MIME", "Multipurpose Internet Mail Extensions"), "Binary Object", "Character Set"),
                    // The offsets, the readings and the survey time are those of a GNSS receiver or base station.
                    related(List.of("GNSS", "Global Navigation Satellite System"),
                            "Applied Offsets", "Vertical Accuracy", "Estimated Precision", "Survey Time"),
                    // The sectors, the work orders and the spatial records are those of a prescription; "variable rate"
                    // is how its definition calls the rates of a work order.
                    related(List.of("Rx", "Prescription"), "Radial Extent", "Work Order", "Spatial Records File"),
                    related(List.of("VRA", "Variable Rate Application"), "Work Order"),
                    // The quantities, the depths and the measures have a unit of measure.
                    related(List.of("UOM", "Unit of Measure"), "Quantity", "Depths", "Measure"),
                    // The codes of a language and of a country are those of the ISO standards, and the Well Known Text
                    // is that of ISO/IEC 13249-3.
                    related(List.of("ISO", "International Organization for Standardization"),
                            "Language Code", "Country Code", "Country Subdivision", "Well Known Text"),
                    // The spatial records are given as a file or a URL.
                    related(List.of("URL", "Uniform Resource Locator"), "Spatial Records File"),
                    // The date and time of an event, and its time zone, are in UTC.
                    related(List.of("UTC", "Coordinated Universal Time"), "Date Time", "Time Zone"))
            .flatMap(List::stream).toList();

    static final List<AbbreviationEntry> ENTRIES = Stream.concat(TERMS.stream(), ABOUT.stream()).toList();

    private AdaptStandardAbbreviations() {
    }

    private static AbbreviationEntry alias(String term, String other) {
        return new AbbreviationEntry(term, other, AbbreviationEntry.Relation.ALIAS);
    }

    private static AbbreviationEntry entry(String abbreviation, String expansion) {
        return new AbbreviationEntry(abbreviation, expansion);
    }
}
