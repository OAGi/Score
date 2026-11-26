package org.oagi.score.gateway.http.api.bie_management.repository.criteria;

import lombok.With;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.DateRangeCriteria;

import java.util.Collection;

public record BiePackageListFilterCriteria(
        LibraryId libraryId,
        @With String name, String versionId, String versionName, String description,
        String den, String businessContext, String version, String remark,
        Collection<BieState> states, Collection<ReleaseId> releaseIds,
        Collection<BiePackageId> biePackageIds,
        Collection<String> ownerLoginIdList,
        Collection<String> updaterLoginIdList,
        DateRangeCriteria lastUpdatedTimestampRange,
        // The search of the external API, which is no screen: the term is looked for as it is written, and the matches
        // are not ordered by how close they are to it.
        @With boolean plainTextSearch) {

    /** The criteria of a search of a screen. */
    public BiePackageListFilterCriteria(LibraryId libraryId,
            String name,
            String versionId,
            String versionName,
            String description,
            String den,
            String businessContext,
            String version,
            String remark,
            Collection<BieState> states,
            Collection<ReleaseId> releaseIds,
            Collection<BiePackageId> biePackageIds,
            Collection<String> ownerLoginIdList,
            Collection<String> updaterLoginIdList,
            DateRangeCriteria lastUpdatedTimestampRange) {
        this(libraryId,
                name,
                versionId,
                versionName,
                description,
                den,
                businessContext,
                version,
                remark,
                states,
                releaseIds,
                biePackageIds,
                ownerLoginIdList,
                updaterLoginIdList,
                lastUpdatedTimestampRange,
                false);
    }

}
