package org.oagi.score.gateway.http.api.agency_id_management.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.oagi.score.gateway.http.api.agency_id_management.model.*;
import org.oagi.score.gateway.http.api.agency_id_management.repository.criteria.AgencyIdListListFilterCriteria;
import org.oagi.score.gateway.http.api.agency_id_management.service.AgencyIdListQueryService;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.AccessPrivilege;
import org.oagi.score.gateway.http.common.model.CorrectedPageResponse;
import org.oagi.score.gateway.http.common.model.DateRangeCriteria;
import org.oagi.score.gateway.http.common.model.NotFoundException;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static java.util.stream.Collectors.toSet;
import static org.oagi.score.gateway.http.common.util.ControllerUtils.pageRequest;
import static org.oagi.score.gateway.http.common.util.StringUtils.hasLength;
import static org.oagi.score.gateway.http.common.util.Utility.separate;

@RestController
@Tag(name = "Agency ID List - Queries", description = "API for retrieving agency ID list-related data")
@RequestMapping("/agency-id-lists")
public class AgencyIdListQueryController {

    @Autowired
    private AgencyIdListQueryService agencyIdListQueryService;

    @Autowired
    private SessionService sessionService;

    @GetMapping(value = "/summaries")
    public List<AgencyIdListSummaryRecord> getAgencyIdListSummaryList(
            @AuthenticationPrincipal AuthenticatedPrincipal user,

            @Parameter(description = "The ID of the release.")
            @RequestParam(name = "releaseId") ReleaseId releaseId) {

        return agencyIdListQueryService.getAgencyIdListSummaryList(sessionService.asScoreUser(user), releaseId);
    }

    @GetMapping(value = "/{agencyIdListManifestId:[\\d]+}")
    public AgencyIdListDetailsRecord getAgencyIdListDetails(
            @AuthenticationPrincipal AuthenticatedPrincipal user,

            @PathVariable("agencyIdListManifestId")
            AgencyIdListManifestId agencyIdListManifestId) {
        AgencyIdListDetailsRecord agencyIdListDetails = agencyIdListQueryService.getAgencyIdListDetails(
                sessionService.asScoreUser(user), agencyIdListManifestId);
        if (agencyIdListDetails == null) {
            throw new NotFoundException();
        }
        return agencyIdListDetails;
    }

    @GetMapping(value = "/{agencyIdListManifestId:[\\d]+}/prev")
    public AgencyIdListDetailsRecord getPrevAgencyIdListDetails(
            @AuthenticationPrincipal AuthenticatedPrincipal user,

            @PathVariable("agencyIdListManifestId")
            AgencyIdListManifestId agencyIdListManifestId) {

        return agencyIdListQueryService.getPrevAgencyIdListDetails(
                sessionService.asScoreUser(user), agencyIdListManifestId);
    }

    @GetMapping()
    public CorrectedPageResponse<AgencyIdListListEntryRecord> getAgencyIdListList(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestParam(name = "libraryId") LibraryId libraryId,
            @RequestParam(name = "releaseId") ReleaseId releaseId,

            @RequestParam(name = "access", required = false)
            String access,

            @RequestParam(name = "states", required = false)
            String states,

            @RequestParam(name = "name", required = false)
            String name,

            @RequestParam(name = "definition", required = false)
            String definition,

            @RequestParam(name = "module", required = false)
            String module,

            @RequestParam(name = "deprecated", required = false)
            String deprecated,

            @RequestParam(name = "ownedByDeveloper", required = false)
            String ownedByDeveloper,

            @RequestParam(name = "newComponent", required = false)
            String newComponent,

            @RequestParam(name = "namespaces", required = false)
            String namespaces,

            @RequestParam(name = "ownerLoginIdList", required = false)
            String ownerLoginIdList,

            @RequestParam(name = "updaterLoginIdList", required = false)
            @Parameter(description = "Comma-separated list of login IDs of updaters to filter the results.")
            String updaterLoginIdList,

            @RequestParam(name = "updateStart", required = false)
            @Parameter(deprecated = true,
                    description = "Deprecated. Replaced by 'lastUpdatedOn'. " +
                            "Filter results to include only releases updated after this timestamp (milliseconds since epoch).")
            String updateStart,

            @RequestParam(name = "updateEnd", required = false)
            @Parameter(deprecated = true,
                    description = "Deprecated. Replaced by 'lastUpdatedOn'. " +
                            "Filter results to include only releases updated before this timestamp (milliseconds since epoch).")
            String updateEnd,

            @RequestParam(name = "lastUpdatedOn", required = false)
            @Parameter(description = "Filter results by last update timestamp range in epoch milliseconds. " +
                    "Format: `[after~before]`. Use `after` to specify the lower bound and `before` for the upper bound.")
            String lastUpdatedOn,

            @RequestParam(name = "sortActive", required = false)
            @Parameter(deprecated = true,
                    description = "Deprecated. Replaced by 'orderBy'. Previously used to specify the active sorting property.")
            String sortActive,

            @RequestParam(name = "sortDirection", required = false)
            @Parameter(deprecated = true,
                    description = "Deprecated. Replaced by 'orderBy'. Previously used to specify sorting direction (ASC/DESC).")
            String sortDirection,

            @RequestParam(name = "orderBy", required = false)
            @Parameter(description = "Sorting criteria for the results. " +
                    "Supports multiple comma-separated properties with an optional '+' (ascending) or '-' (descending) prefix. " +
                    "If no prefix is specified, ascending order is applied by default. " +
                    "Example: `-releaseNum,+lastUpdateTimestamp,state` is equivalent to `releaseNum desc, lastUpdateTimestamp asc, state asc`.")
            String orderBy,

            @RequestParam(name = "expandTerms", required = false)
            @Parameter(description = "Search the name also with the terms that mean the same, such as the abbreviations "
                    + "of the library (default true). A response lists in `alsoSearchedAs` the terms that were searched "
                    + "as well; `false` searches the name as it is written.")
            Boolean expandTerms,

            @RequestParam(name = "pageIndex", required = false, defaultValue = "0")
            @Parameter(description = "Index of the page to retrieve (zero-based). " +
                    "If a negative value is provided, pagination is ignored and all results are returned.")
            Integer pageIndex,

            @RequestParam(name = "pageSize", required = false, defaultValue = "10")
            @Parameter(description = "Number of records per page. " +
                    "If a negative value is provided, pagination is ignored and all results are returned.")
            Integer pageSize) {


        AgencyIdListListFilterCriteria filterCriteria = new AgencyIdListListFilterCriteria(
                libraryId, releaseId,
                name, definition, module,
                (hasLength(deprecated)) ? "true".equals(deprecated) : null,
                (hasLength(ownedByDeveloper)) ? "true".equals(ownedByDeveloper) : null,
                (hasLength(newComponent)) ? "true".equals(newComponent) : null,
                (hasLength(access)) ? AccessPrivilege.valueOf(access) : null,
                separate(states).map(e -> CcState.valueOf(e)).collect(toSet()),
                separate(namespaces).map(e -> NamespaceId.from(e)).collect(toSet()),
                separate(ownerLoginIdList).collect(toSet()),
                separate(updaterLoginIdList).collect(toSet()),
                (StringUtils.hasLength(lastUpdatedOn)) ?
                        DateRangeCriteria.create(lastUpdatedOn) :
                        (StringUtils.hasLength(updateStart) || StringUtils.hasLength(updateEnd)) ?
                                DateRangeCriteria.create(
                                        StringUtils.hasLength(updateStart) ? Long.valueOf(updateStart) : null,
                                        StringUtils.hasLength(updateEnd) ? Long.valueOf(updateEnd) : null) : null
        ).withExpandTerms(!Boolean.FALSE.equals(expandTerms));

        PageRequest pageRequest =
                (StringUtils.hasLength(orderBy)) ? pageRequest(pageIndex, pageSize, orderBy) :
                        pageRequest(pageIndex, pageSize, sortActive, sortDirection);

        var searchResult = agencyIdListQueryService.getAgencyIdListListCorrectingSpelling(
                sessionService.asScoreUser(user), filterCriteria, pageRequest);

        return CorrectedPageResponse.of(searchResult, pageRequest);
    }

    @GetMapping(value = "/check-uniqueness")
    public boolean checkUniqueness(
            @AuthenticationPrincipal AuthenticatedPrincipal user,

            @RequestParam(name = "releaseId") ReleaseId releaseId,

            @RequestParam(name = "agencyIdListManifestId", required = false)
            AgencyIdListManifestId agencyIdListManifestId,

            @RequestParam(name = "listId")
            String listId,

            @RequestParam(name = "agencyIdListValueManifestId", required = false)
            AgencyIdListValueManifestId agencyIdListValueManifestId,

            @RequestParam(name = "versionId")
            String versionId) {

        return agencyIdListQueryService.hasSameAgencyIdList(sessionService.asScoreUser(user),
                releaseId, agencyIdListManifestId, agencyIdListValueManifestId, listId, versionId);
    }

    @GetMapping(value = "/has-active")
    public boolean hasActiveAgencyIdList(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestParam(name = "releaseId") ReleaseId releaseId) {

        return agencyIdListQueryService.hasActiveAgencyIdList(sessionService.asScoreUser(user), releaseId);
    }

    @GetMapping(value = "/check-name-uniqueness")
    public boolean checkNameUniqueness(
            @AuthenticationPrincipal AuthenticatedPrincipal user,

            @RequestParam(name = "releaseId") ReleaseId releaseId,

            @RequestParam(name = "agencyIdListManifestId", required = false)
            AgencyIdListManifestId agencyIdListManifestId,

            @RequestParam(name = "agencyIdListName") String agencyIdListName) {

        return agencyIdListQueryService.hasSameNameAgencyIdList(sessionService.asScoreUser(user),
                releaseId, agencyIdListManifestId, agencyIdListName);
    }
}
