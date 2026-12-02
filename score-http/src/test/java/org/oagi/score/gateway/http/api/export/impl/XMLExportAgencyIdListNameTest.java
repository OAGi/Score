package org.oagi.score.gateway.http.api.export.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListSummaryRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListValueManifestId;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListValueSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.CcDocument;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListSummaryRecord;
import org.oagi.score.gateway.http.api.export.impl.XMLExportSchemaModuleVisitor.SchemeOrListInfo;
import org.oagi.score.gateway.http.api.export.model.BDTSimple;

import java.math.BigInteger;
import java.util.regex.Matcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Only some Agency ID List and Code List names state the agency, the ID and the version of the list;
 * other names fall back to the list's own fields (Issue #795).
 */
class XMLExportAgencyIdListNameTest {

    @Test
    void readsTheAgencyTheIdAndTheVersionFromTheName() {
        Matcher name = XMLExportSchemaModuleVisitor.AGENCY_ID_LIST_NAME.matcher("clm63055D16B_AgencyIdentification");

        assertTrue(name.matches());
        assertEquals("6", name.group(1));
        assertEquals("3055", name.group(2));
        assertEquals("D16B", name.group(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"AgencyIdentification", "clm", "clm6", "clm63055D16B", "clm63055_AgencyIdentification",
            "clm6_D16B_Agency", "xyz63055D16B_AgencyIdentification", "My Agency ID List"})
    void readsNothingFromAnotherName(String name) {
        assertFalse(XMLExportSchemaModuleVisitor.AGENCY_ID_LIST_NAME.matcher(name).matches(), name);
    }

    @Test
    void agencyIdListFallsBackToStructuredFieldsWhenNameIsNotClm() {
        CcDocument ccDocument = mock(CcDocument.class);
        AgencyIdListValueManifestId agencyValId = new AgencyIdListValueManifestId(BigInteger.valueOf(10));
        AgencyIdListValueSummaryRecord agencyVal = mock(AgencyIdListValueSummaryRecord.class);
        when(agencyVal.value()).thenReturn("302");
        when(ccDocument.getAgencyIdListValue(agencyValId)).thenReturn(agencyVal);

        AgencyIdListSummaryRecord agencyIdList = new AgencyIdListSummaryRecord(
                null, null, null, null, null,
                "AgencyIdentification", "3055", "D16B",
                null, null, agencyValId, null, false, null, null, null, null, null);

        XMLExportSchemaModuleVisitor visitor = new XMLExportSchemaModuleVisitor(ccDocument, null);
        SchemeOrListInfo info = visitor.resolveSchemeOrList(agencyIdList, null, null);

        assertEquals(new SchemeOrListInfo("3055", "D16B", "302", "False"), info);
    }

    @Test
    void agencyIdListHandlesMissingAgencyValueInFallback() {
        CcDocument ccDocument = mock(CcDocument.class);
        AgencyIdListSummaryRecord agencyIdList = new AgencyIdListSummaryRecord(
                null, null, null, null, null,
                "AgencyIdentification", "3055", "D16B",
                null, null, null, null, false, null, null, null, null, null);

        XMLExportSchemaModuleVisitor visitor = new XMLExportSchemaModuleVisitor(ccDocument, null);
        SchemeOrListInfo info = visitor.resolveSchemeOrList(agencyIdList, null, null);

        assertEquals("3055", info.id());
        assertEquals("D16B", info.versionId());
        assertNull(info.agencyId());
        assertEquals("False", info.modificationAllowedIndicator());
    }

    @Test
    void codeListParsesClmNameAndFallsBackToStructuredFieldsOtherwise() {
        CcDocument ccDocument = mock(CcDocument.class);
        AgencyIdListValueManifestId agencyValId = new AgencyIdListValueManifestId(BigInteger.valueOf(20));
        AgencyIdListValueSummaryRecord agencyVal = mock(AgencyIdListValueSummaryRecord.class);
        when(agencyVal.value()).thenReturn("6");
        when(ccDocument.getAgencyIdListValue(agencyValId)).thenReturn(agencyVal);

        BDTSimple bdtSimple = mock(BDTSimple.class);
        when(bdtSimple.getName()).thenReturn("CurrencyCodeType");

        CodeListSummaryRecord clmCodeList = new CodeListSummaryRecord(
                null, null, null, null, null, agencyValId,
                "clm542173A20081107_CurrencyCode", "4217", "2008-11-07",
                null, null, false, null, null, null, null, null);

        CodeListSummaryRecord customCodeList = new CodeListSummaryRecord(
                null, null, null, null, null, agencyValId,
                "CustomStatusCode", "STATUS", "1.0",
                null, null, false, null, null, null, null, null);

        XMLExportSchemaModuleVisitor visitor = new XMLExportSchemaModuleVisitor(ccDocument, null);

        assertEquals(new SchemeOrListInfo("42173A", "2008-11-07", "5", "True"),
                visitor.resolveSchemeOrList(null, clmCodeList, bdtSimple));
        assertEquals(new SchemeOrListInfo("STATUS", "1.0", "6", "False"),
                visitor.resolveSchemeOrList(null, customCodeList, bdtSimple));
    }
}
