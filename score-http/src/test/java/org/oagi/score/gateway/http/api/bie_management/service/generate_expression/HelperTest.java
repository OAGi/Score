package org.oagi.score.gateway.http.api.bie_management.service.generate_expression;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;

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

    private static String typeNameOfListId(String listId) {
        return Helper.getAgencyListTypeName(new AgencyIdListSummaryRecord(
                null, null, null, null, null,
                "Agency List", listId, "1", null, null,
                null, null, false, CcState.WIP, null,
                null, null, List.of()), null);
    }
}
