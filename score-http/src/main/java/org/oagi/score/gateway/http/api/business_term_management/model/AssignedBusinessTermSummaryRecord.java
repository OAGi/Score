package org.oagi.score.gateway.http.api.business_term_management.model;

import java.math.BigInteger;

public record AssignedBusinessTermSummaryRecord(
        BigInteger bieId,
        String bieType,
        BusinessTermId businessTermId,
        boolean primaryIndicator,
        String typeCode) {
}
