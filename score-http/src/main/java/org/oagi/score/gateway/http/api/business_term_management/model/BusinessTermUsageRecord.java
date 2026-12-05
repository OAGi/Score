package org.oagi.score.gateway.http.api.business_term_management.model;

import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextSummaryRecord;

import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.WhoAndWhen;

import java.util.List;

/**
 * A top-level BIE that a business term is assigned in, with the nodes of it that the term is assigned to.
 */
public record BusinessTermUsageRecord(
        TopLevelAsbiepId topLevelAsbiepId,
        String propertyTerm,
        String displayName,
        String version,
        BieState state,
        ReleaseId releaseId,
        String releaseNum,
        UserSummaryRecord owner,
        WhoAndWhen lastUpdated,
        List<BusinessContextSummaryRecord> businessContexts,
        List<BusinessTermUsageNodeRecord> nodes) {
}
