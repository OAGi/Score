package org.oagi.score.gateway.http.api.business_term_management.model;

import org.oagi.score.gateway.http.common.model.Guid;
import org.oagi.score.gateway.http.common.model.WhoAndWhen;

public record BusinessTermListEntryRecord(
        BusinessTermId businessTermId,
        Guid guid,
        String businessTerm,
        String definition,
        String comment,
        String externalReferenceId,
        String externalReferenceUri,
        WhoAndWhen created,
        WhoAndWhen lastUpdated,
        boolean used,
        int usedOnComponentCount,
        // Of the BIEs that have it on the same component: how many have a business context of the BIE asked for, and how many exactly its contexts.
        int sharedContextCount,
        int sameContextCount) {

}
