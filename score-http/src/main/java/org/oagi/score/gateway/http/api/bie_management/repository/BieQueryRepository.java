package org.oagi.score.gateway.http.api.bie_management.repository;

import org.oagi.score.gateway.http.api.bie_management.model.BieListEntryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.BieSet;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.repository.criteria.BieListFilterCriteria;
import org.oagi.score.gateway.http.api.info_management.model.SummaryBie;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseCountRecord;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.tenant_management.model.TenantId;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;

import java.util.List;

public interface BieQueryRepository {

    /**
     * Counts the BIEs of each release among those that the criteria keep (the criteria should name no release); a release that has
     * none is left out.
     *
     * @param withBusinessTerm {@code true} to count only the BIEs that have a business term assigned.
     */
    List<ReleaseCountRecord> getBieCountList(BieListFilterCriteria filterCriteria, boolean withBusinessTerm);

    ResultAndCount<BieListEntryRecord> getBieList(
            BieListFilterCriteria filterCriteria, PageRequest pageRequest);

    /**
     * The distinct display names that the BIEs of the list have, which the list is searched by besides the DEN.
     */
    List<String> getDistinctDisplayNameList();

    List<SummaryBie> getSummaryBieList(
            LibraryId libraryId, ReleaseId releaseId, boolean tenantEnabled, List<TenantId> userTenantIds);

    BieSet getBieSet(TopLevelAsbiepId topLevelAsbiepId, boolean used);

}
