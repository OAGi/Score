package org.oagi.score.gateway.http.api.abbreviation_management.service;

import org.oagi.score.gateway.http.api.abbreviation_management.model.AbbreviationEntry;

import static org.oagi.score.gateway.http.api.abbreviation_management.model.AbbreviationEntry.related;

import java.util.List;
import java.util.stream.Stream;

/**
 * The abbreviations of the connectSpec library, read from the definitions of the components of its releases 10.6
 * through 10.10.3 and kept as a list until they are kept in the database. An abbreviation that is spelled out in the
 * definitions of the components that have it in their names is here with the words that most definitions use. The
 * abbreviations are those of all the releases together, for one that a release lacks may be used by another.
 */
final class ConnectSpecAbbreviations {

    /**
     * The name that identifies the library: its id is given by each database, so it is not the same in every one.
     */
    static final String LIBRARY_NAME = "connectSpec";

    static final String VERSION = "1";

    static final List<AbbreviationEntry> TERMS = List.of(
            entry("ABIE", "Aggregate Business Information Entity"),
            entry("ASN", "Advance Ship Notice"),
            entry("ASN", "Advanced Shipment Notice"),
            entry("BOD", "Business Object Document"),
            entry("BOM", "Bill of Material"),
            entry("CAD", "Computer Aided Design"),
            entry("CAS", "Chemical Abstracts Service"),
            entry("CLU", "Common Land Unit"),
            entry("CSM", "Component Supplier Management"),
            entry("CTE", "Critical Tracking Event"),
            entry("DCE", "Distributed Computing Environment"),
            entry("DOO", "Distributed Order Orchestrating"),
            entry("EFT", "Electronic Funds Transfer"),
            entry("EIN", "Employer Identification Number"),
            entry("ERS", "Evaluated Receipt Settlement"),
            entry("GL", "General Ledger"),
            entry("GLN", "Global Location Number"),
            entry("HRMS", "Human Resource Management System"),
            entry("IANA", "Internet Assigned Numbers Authority"),
            entry("ICAO", "International Civil Aviation Organization"),
            entry("IETF", "Internet Engineering Task Force"),
            entry("KDE", "Key Data Elements"),
            entry("KSA", "Knowledge Skills and Attitude"),
            entry("LCN", "Logistics Control Number"),
            entry("LSA", "Logistics Support Analysis"),
            entry("LSAR", "Logistics Support Analysis Records"),
            entry("LSP", "Logistics Service Provider"),
            entry("MFAG", "Medical First Aid Guide"),
            entry("MSA", "Master Services Agreement"),
            // The definitions spell it "Carriers"; the name that the National Motor Freight Traffic Association gives
            // its classification is "Classification".
            entry("NMFC", "National Motor Freight Carriers"),
            entry("NMFC", "National Motor Freight Classification"),
            entry("OS", "Operating System"),
            entry("OSF", "Open Software Foundation"),
            entry("PLSS", "Public Land Survey System"),
            entry("RFQ", "Request for Quote"),
            entry("RPC", "Remote Procedure Call"),
            entry("SEPA", "Single Euro Payments Area"),
            entry("TCN", "Transportation Control Number"),
            entry("TL", "Truck Load"),
            entry("TRU", "Traceable Resource Unit"),
            entry("UCC", "Uniform Code Council"),
            entry("UCC", "Uniform Commercial Code"),
            entry("UNSPSC", "United Nations Standard Products and Services Code"),
            entry("UOM", "Unit of Measure"),
            entry("UUID", "Universally Unique Identifier"),
            entry("WBS", "Work Breakdown Structure"),
            entry("WIP", "Work in Progress"),
            entry("WIP", "Work in Process"));

    /**
     * What the definitions say of an abbreviation, where the names of the components do not: the components that a
     * definition names it, or what it stands for, in, taken from the definitions of the releases 10.6 through 10.10.3.
     * A search for the abbreviation includes their names. Where the definitions only mention it on the side, or in
     * nearly every component, as the BOD is, it is not here.
     */
    private static final List<AbbreviationEntry> ABOUT = Stream.of(
                    // ShowShipment may function as one, and ReceiveDelivery as equivalent; the packing slip quantity is
                    // obtained from it.
                    related(List.of("ASN", "Advance Ship Notice", "Advanced Shipment Notice"),
                            "Shipment", "Receive Delivery", "Packing Slip Quantity", "Last Shipment Reference"),
                    // The Bill of Material structure is created from a part list, and an item master has one.
                    related(List.of("BOM", "Bill of Material"), "Part List", "Item Master", "Reference Designator"),
                    related(List.of("CAD", "Computer Aided Design"),
                            "Reference Designator", "Find Number", "Attachment", "Item Nonconformance"),
                    related(List.of("CAS", "Chemical Abstracts Service"), "Substance"),
                    related(List.of("CSM", "Component Supplier Management"), "Price List", "Catalog"),
                    related(List.of("CTE", "Critical Tracking Event"), "TRU Role", "Traceable Resource Unit"),
                    related(List.of("TRU", "Traceable Resource Unit"),
                            "Container State", "Critical Tracking Event", "CTE Identifier"),
                    // The definition of the UUID gives its history: the Open Software Foundation made it for the
                    // Distributed Computing Environment, with the Remote Procedure Call, and the IETF published it.
                    related(List.of("DCE", "Distributed Computing Environment", "OSF", "Open Software Foundation",
                            "RPC", "Remote Procedure Call", "IETF", "Internet Engineering Task Force"), "UUID"),
                    related(List.of("DOO", "Distributed Order Orchestrating", "LSP", "Logistics Service Provider"),
                            "Shipment Request"),
                    related(List.of("EFT", "Electronic Funds Transfer"),
                            "Check", "Payment Method", "Payment Authorization", "Response Code"),
                    related(List.of("EIN", "Employer Identification Number"), "NAICS Code"),
                    related(List.of("ERS", "Evaluated Receipt Settlement"), "Match Document", "Invoice Ledger Entry"),
                    related(List.of("GL", "General Ledger"),
                            "Budget Ledger", "Actual Ledger", "Payable", "Receivable", "Chart Of Accounts",
                            "Costing Activity"),
                    related(List.of("HRMS", "Human Resource Management System"),
                            "Location Service", "Personnel", "Employee Work Time"),
                    related(List.of("IANA", "Internet Assigned Numbers Authority"), "Content Type", "Metadata"),
                    related(List.of("ICAO", "International Civil Aviation Organization"), "Wind Speed"),
                    related(List.of("LSA", "Logistics Support Analysis", "LSAR", "Logistics Support Analysis Records"),
                            "Training Analysis", "Logistics Control Number"),
                    related(List.of("MFAG", "Medical First Aid Guide"), "Hazardous Material"),
                    related(List.of("NMFC", "National Motor Freight Carriers", "National Motor Freight Classification"),
                            "Freight Classification", "Freight Item Group"),
                    related(List.of("PLSS", "Public Land Survey System"),
                            "Township", "Range Number", "Section Number", "Principal Meridian"),
                    related(List.of("RFQ", "Request for Quote"), "Quote", "Qualification Term", "Professional Qualification"),
                    related(List.of("TL", "Truck Load"), "Ship Unit Quantity"),
                    // The Incoterms are found in the Uniform Commercial Code, and the Uniform Code Council makes the
                    // serialized shipping container codes that a tracking number can be.
                    related(List.of("UCC"), "Incoterms Code", "Transportation Term", "Tracking Identifier", "Pro Number Identifier"),
                    related(List.of("Uniform Commercial Code"), "Incoterms Code", "Transportation Term"),
                    related(List.of("Uniform Code Council"), "Tracking Identifier", "Pro Number Identifier"),
                    related(List.of("UOM", "Unit of Measure"),
                            "Code List", "Inventory Balance", "Inventory Count", "Data Collects", "Packaging"),
                    related(List.of("WBS", "Work Breakdown Structure"), "Work Breakdown Element", "Project Master"),
                    related(List.of("WIP", "Work in Progress", "Work in Process"),
                            "Sequence Schedule", "Production Performance", "Dispatch Resource",
                            "Shop Floor Control Resource"))
            .flatMap(List::stream).toList();

    static final List<AbbreviationEntry> ENTRIES = Stream.concat(TERMS.stream(), ABOUT.stream()).toList();

    private ConnectSpecAbbreviations() {
    }

    private static AbbreviationEntry entry(String abbreviation, String expansion) {
        return new AbbreviationEntry(abbreviation, expansion);
    }
}
