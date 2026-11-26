package org.oagi.score.gateway.http.api.bie_management.service;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BieRepositoryReusePathTest {

    @Test
    void keepsAComponentWithGroupInItsName() {
        BieReuseReport report = new BieReuseReport();
        // ASCCP-2 stands for a group, which the names of the shown ASCCPs do not have.
        report.setPath("ASCCP-1>ACC-1>ASCC-1>ASCCP-2>ACC-2>ASCC-2");
        report.setReusedPropertyTerm("Data Area");

        assertThat(BieRepository.pathToDisplay(report, Map.of("ASCCP-1", "Acknowledge UOM Group")))
                .isEqualTo("/Acknowledge UOM Group/Data Area");
    }
}
