package org.oagi.score.gateway.http.api.bie_management.service.generate_expression;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListSummaryRecord;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HelperTest {

    @Test
    void agencyListTypeNameSupportsAnUnsetAgencyIdListValue() {
        AgencyIdListSummaryRecord agencyIdList = new AgencyIdListSummaryRecord(
                null, null, null, null, null,
                "Agency List", "AgencyList", "1", null, null,
                null, null, false, CcState.WIP, null,
                null, null, List.of());

        assertEquals("il_1_agencyListContentType_AgencyList",
                Helper.getAgencyListTypeName(agencyIdList, null));
    }

    @Test
    void agencyListTypeNameHasOnlyWhatXmlAndOpenApiNamesAllow() {
        String slash = typeNameOfListId("UN/ECE_Rec20:a");
        String colon = typeNameOfListId("UN:ECE_Rec20:a");

        assertTrue(slash.matches("[A-Za-z0-9._-]+"), slash);
        assertTrue(slash.startsWith("il_1_agencyListContentType_UN_ECE_Rec20_a_"), slash);
        assertNotEquals(slash, colon);
        assertEquals("il_1_agencyListContentType_UN.ECE-Rec_20", typeNameOfListId("UN.ECE-Rec 20"));
    }

    @Test
    void listTypeNamesLeaveOutPunctuationOfTheName() {
        for (String name : List.of("Country/Region Code", "Currency (ISO 4217) Code", "R&D Code", "(Code)", "/ &")) {
            for (String typeName : List.of(typeNameOfCodeList(name), typeNameOfAgencyList(name),
                    Helper.getCodeListTypeName(codeList(name), null, e -> e),
                    Helper.getAgencyListTypeName(agencyIdList(name, "AgencyList"), null, e -> e))) {
                assertTrue(typeName.matches("[A-Za-z0-9._-]+"), typeName);
                // BIE Express for OpenAPI re-cases each part between underscores and refuses an empty one.
                for (String part : typeName.split("_", -1)) {
                    assertTrue(!part.isEmpty(), typeName);
                }
            }
        }
    }

    @Test
    void listTypeNamesThatDifferOnlyInPunctuationStayDifferent() {
        assertNotEquals(typeNameOfCodeList("R&D Code"), typeNameOfCodeList("R/D Code"));
        assertNotEquals(typeNameOfAgencyList("R&D Code"), typeNameOfAgencyList("R/D Code"));
    }

    @Test
    void listTypeNamesKeepANameThatIsAllowed() {
        assertEquals("cl_1_countryCodeContentType_CountryCode", typeNameOfCodeList("Country Code"));
        assertEquals("cl_1_iso-4217.codeContentType_CountryCode", typeNameOfCodeList("ISO-4217.Code"));
        assertEquals("il_1_국가ContentType_AgencyList",
                Helper.getAgencyListTypeName(agencyIdList("국가", "AgencyList"), null, e -> e));
    }

    private static String typeNameOfCodeList(String name) {
        return Helper.getCodeListTypeName(codeList(name), null);
    }

    private static CodeListSummaryRecord codeList(String name) {
        return new CodeListSummaryRecord(
                null, null, null, null, null, null,
                name, "CountryCode", "1", null, null,
                false, CcState.WIP, null,
                null, null, List.of());
    }

    private static String typeNameOfAgencyList(String name) {
        return Helper.getAgencyListTypeName(agencyIdList(name, "AgencyList"), null);
    }

    private static AgencyIdListSummaryRecord agencyIdList(String name, String listId) {
        return new AgencyIdListSummaryRecord(
                null, null, null, null, null,
                name, listId, "1", null, null,
                null, null, false, CcState.WIP, null,
                null, null, List.of());
    }

    private static String typeNameOfListId(String listId) {
        return Helper.getAgencyListTypeName(agencyIdList("Agency List", listId), null);
    }
}
