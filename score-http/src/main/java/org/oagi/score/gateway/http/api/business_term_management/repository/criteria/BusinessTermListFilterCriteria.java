package org.oagi.score.gateway.http.api.business_term_management.repository.criteria;

import lombok.With;
import jakarta.annotation.Nullable;
import org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieId;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieId;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.DateRangeCriteria;

import java.util.Collection;

/**
 * Represents filtering criteria for querying a list of business terms.
 */
public record BusinessTermListFilterCriteria(
        @With String businessTerm,
        String externalReferenceUri,
        String externalReferenceId,
        String definition,
        String comment,

        @Nullable Collection<String> bieTypeList,
        @Nullable Boolean searchByCC,
        @Nullable Collection<AsbieId> byAssignedAsbieIdList,
        @Nullable Collection<BbieId> byAssignedBbieIdList,

        @Nullable Collection<String> updaterLoginIdList,
        @Nullable DateRangeCriteria lastUpdatedTimestampRange,

        // Counts the BIEs that have each term on the same component as this node (at most one of them is given).
        @Nullable AsbieId usedOnAsbieId,
        @Nullable BbieId usedOnBbieId,

        // Only the terms that are assigned in a BIE that has one of these business contexts.
        @Nullable Collection<BusinessContextId> businessContextIdList,

        // Only the terms that are assigned in a BIE of one of these releases (a BIE that meets this and the business contexts).
        @Nullable Collection<ReleaseId> releaseIdList) {

}