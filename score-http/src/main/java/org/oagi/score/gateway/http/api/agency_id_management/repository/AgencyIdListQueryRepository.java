package org.oagi.score.gateway.http.api.agency_id_management.repository;

import org.oagi.score.gateway.http.api.agency_id_management.model.*;
import org.oagi.score.gateway.http.api.agency_id_management.repository.criteria.AgencyIdListListFilterCriteria;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScManifestId;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface AgencyIdListQueryRepository {

    // Summary

    /** The agency identification lists with these manifest ids (each with its values). */
    List<AgencyIdListSummaryRecord> getAgencyIdListSummaryListByManifestIds(Collection<AgencyIdListManifestId> agencyIdListManifestIds);

    /** The release of each of these manifests; a manifest that does not exist is not in the map. */
    java.util.Map<AgencyIdListManifestId, ReleaseId> getAgencyIdListReleaseIds(Collection<AgencyIdListManifestId> agencyIdListManifestIds);

    /** The release of the agency identification list manifest, or null when there is none. */
    ReleaseId getAgencyIdListReleaseId(AgencyIdListManifestId agencyIdListManifestId);

    AgencyIdListSummaryRecord getAgencyIdListSummary(
            AgencyIdListManifestId agencyIdListManifestId);

    List<AgencyIdListSummaryRecord> getAgencyIdListSummaryList();

    List<AgencyIdListSummaryRecord> getAgencyIdListSummaryList(ReleaseId releaseId);

    List<AgencyIdListSummaryRecord> getAgencyIdListSummaryList(Collection<ReleaseId> releaseIdList);

    List<AgencyIdListSummaryRecord> getAgencyIdListSummaryList(LibraryId libraryId, String releaseNum, CcState state);

    /**
     * Every Agency ID List of the release, with what it takes to decide whether it can be offered for a node and which list
     * of another release it matches (no values), ordered by manifest.
     */
    List<org.oagi.score.gateway.http.api.cc_management.model.ValueListCandidate<AgencyIdListManifestId>> getAgencyIdListCandidateList(ReleaseId releaseId);

    /** The manifest of every Agency ID List that an approved primitive of the DT names, whatever state the list is in. */
    Set<AgencyIdListManifestId> getNamedAgencyIdListManifestIdsByDtManifestId(DtManifestId dtManifestId);

    /** The manifest of every Agency ID List that an approved primitive of the DT_SC names, whatever state the list is in. */
    Set<AgencyIdListManifestId> getNamedAgencyIdListManifestIdsByDtScManifestId(DtScManifestId dtScManifestId);

    List<AgencyIdListSummaryRecord> getAgencyIdListSummaryListInStates(
            ReleaseId releaseId, List<CcState> states);

    List<AgencyIdListSummaryRecord> getAgencyIdListSummaryListByBccpManifestIdInStates(
            BccpManifestId bccpManifestId, List<CcState> states);

    List<AgencyIdListSummaryRecord> getAgencyIdListSummaryListByDtScManifestIdInStates(
            DtScManifestId dtScManifestId, List<CcState> states);

    // Details

    AgencyIdListDetailsRecord getAgencyIdListDetails(
            AgencyIdListManifestId agencyIdListManifestId);

    AgencyIdListDetailsRecord getPrevAgencyIdListDetails(
            AgencyIdListManifestId agencyIdListManifestId);

    // Values
    List<AgencyIdListValueSummaryRecord> getAgencyIdListValueSummaryList();

    List<AgencyIdListValueSummaryRecord> getAgencyIdListValueSummaryList(ReleaseId releaseId);

    AgencyIdListValueSummaryRecord getAgencyIdListValueSummary(
            AgencyIdListValueManifestId agencyIdListValueManifestId);

    List<AgencyIdListValueDetailsRecord> getAgencyIdListValueDetailsList(
            AgencyIdListManifestId agencyIdListManifestId);

    AgencyIdListValueDetailsRecord getAgencyIdListValueDetails(
            AgencyIdListValueManifestId agencyIdListValueManifestId);

    ResultAndCount<AgencyIdListListEntryRecord> getAgencyIdListList(
            AgencyIdListListFilterCriteria filterCriteria, PageRequest pageRequest);

    /**
     * The distinct names of the agency ID lists of every release, which the list is searched by.
     */
    List<String> getDistinctAgencyIdListNameList();

    boolean hasRecordsByNamespaceId(NamespaceId namespaceId);

    /**
     * The Code Lists, and the other Agency ID Lists, that use a value of the given Agency ID List, each told by its kind
     * and name.
     */
    List<String> getComponentsUsingValuesOf(AgencyIdListManifestId agencyIdListManifestId);

    /**
     * The same as {@link #getComponentsUsingValuesOf}, but only those that are neither in {@code WIP} nor
     * {@code Deleted} state: a component that has left WIP must not lose the list it uses by the list being deleted.
     */
    List<String> getComponentsBeyondWipUsingValuesOf(AgencyIdListManifestId agencyIdListManifestId);

    int countActiveAgencyIdLists(AgencyIdListManifestId excludedAgencyIdListManifestId);

    /** How many Agency ID Lists of the release are not deleted, with no filter of a list page. */
    int countActiveAgencyIdLists(ReleaseId releaseId);

    boolean hasSameAgencyIdList(ReleaseId releaseId,
                                AgencyIdListManifestId agencyIdListManifestId,
                                AgencyIdListValueManifestId agencyIdListValueManifestId,
                                String listId, String versionId);

    boolean hasSameNameAgencyIdList(ReleaseId releaseId,
                                    AgencyIdListManifestId agencyIdListManifestId,
                                    String agencyIdListName);

}
