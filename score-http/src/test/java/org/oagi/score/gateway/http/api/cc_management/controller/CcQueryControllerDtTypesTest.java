package org.oagi.score.gateway.http.api.cc_management.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CcQueryControllerDtTypesTest {

    @Test
    void oneKindNarrowsTheDataTypes() {
        assertEquals(Boolean.TRUE, CcQueryController.parseBdt("BDT"));
        assertEquals(Boolean.FALSE, CcQueryController.parseBdt("CDT"));
    }

    @Test
    void bothKindsOrNeitherDoNotNarrowThem() {
        assertNull(CcQueryController.parseBdt(null));
        assertNull(CcQueryController.parseBdt("CDT,BDT"));
        // what the Create DT dialog sends
        assertNull(CcQueryController.parseBdt("Core,Default,Unqualified,Qualified"));
    }
}
