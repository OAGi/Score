package org.oagi.score.gateway.http.api.code_list_management.repository;

import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListValueManifestId;
import org.oagi.score.gateway.http.api.bie_management.model.CodeListBieReferenceRecord;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScManifestId;
import org.oagi.score.gateway.http.api.code_list_management.model.*;
import org.oagi.score.gateway.http.api.code_list_management.repository.criteria.CodeListListFilterCriteria;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseCountRecord;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.AccessPrivilege;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface CodeListQueryRepository {

    /** The code lists with these manifest ids (each with its values). */
    List<CodeListSummaryRecord> getCodeListSummaryListByManifestIds(Collection<CodeListManifestId> codeListManifestIds);

    /** The release of each of these code list manifests; a manifest that does not exist is not in the map. */
    java.util.Map<CodeListManifestId, ReleaseId> getCodeListReleaseIds(Collection<CodeListManifestId> codeListManifestIds);

    /** The release of the code list manifest, or null when there is none. */
    ReleaseId getCodeListReleaseId(CodeListManifestId codeListManifestId);

    CodeListSummaryRecord getCodeListSummary(
            CodeListManifestId codeListManifestId);

    /**
     * The name of the Agency ID List that the value belongs to when that list is in {@code Deleted} state, or
     * {@code null} when the value is {@code null}, or its list is not deleted.
     */
    String getDeletedAgencyIdListName(AgencyIdListValueManifestId agencyIdListValueManifestId);

    /**
     * The name of the Agency ID List that the value belongs to when that list is in neither {@code Production} nor
     * {@code Published} state, or {@code null} when the value is {@code null}, or its list is in one of them.
     */
    String getUnfinishedAgencyIdListName(AgencyIdListValueManifestId agencyIdListValueManifestId);

    /**
     * Counts the code lists of each release of the library; a release that has none is left out.
     *
     * @param access           keeps what the list keeps for it; {@code null} for all.
     * @param ownedByDeveloper {@code true} or {@code false} to count only the code lists of developers or of end users; {@code null} for all.
     */
    List<ReleaseCountRecord> getCodeListCountList(LibraryId libraryId, AccessPrivilege access, Boolean ownedByDeveloper);

    List<CodeListSummaryRecord> getCodeListSummaryList();

    List<CodeListSummaryRecord> getCodeListSummaryList(ReleaseId releaseId);

    List<CodeListSummaryRecord> getCodeListSummaryList(Collection<ReleaseId> releaseIdList);

    List<CodeListSummaryRecord> getCodeListSummaryList(LibraryId libraryId, String releaseNum, CcState state);

    /**
     * Every Code List of the release, with what it takes to decide whether it can be offered for a node and which list of
     * another release it matches (no values), ordered by manifest.
     */
    List<org.oagi.score.gateway.http.api.cc_management.model.ValueListCandidate<CodeListManifestId>> getCodeListCandidateList(ReleaseId releaseId);

    /** The manifest of every Code List that an approved primitive of the DT names, whatever state the list is in. */
    Set<CodeListManifestId> getNamedCodeListManifestIdsByDtManifestId(DtManifestId dtManifestId);

    /** The manifest of every Code List that an approved primitive of the DT_SC names, whatever state the list is in. */
    Set<CodeListManifestId> getNamedCodeListManifestIdsByDtScManifestId(DtScManifestId dtScManifestId);

    /**
     * Returns the top-level BIEs that currently assign the given code list.
     *
     * <p>This reverse lookup is used when validating code-list state changes so
     * a code list cannot be moved below one of its dependent BIEs.</p>
     *
     * @param codeListManifestId target code list
     * @return assigned-BIE summaries for inverse dependency validation
     */
    List<CodeListBieReferenceRecord> getAssignedBieSummaryList(CodeListManifestId codeListManifestId);

    // Details

    CodeListDetailsRecord getCodeListDetails(
            CodeListManifestId codeListManifestId);

    CodeListDetailsRecord getPrevCodeListDetails(
            CodeListManifestId codeListManifestId);

    List<CodeListValueDetailsRecord> getCodeListValueDetailsList(
            CodeListManifestId codeListManifestId);

    CodeListValueDetailsRecord getCodeListValueDetails(
            CodeListValueManifestId codeListValueManifestId);

    ResultAndCount<CodeListListEntryRecord> getCodeListList(
            CodeListListFilterCriteria filterCriteria, PageRequest pageRequest);

    /**
     * The distinct names of the code lists of every release, which the list is searched by.
     */
    List<String> getDistinctCodeListNameList();

    boolean hasRecordsByNamespaceId(NamespaceId namespaceId);

    boolean hasSameCodeList(ReleaseId releaseId,
                            CodeListManifestId codeListManifestId,
                            AgencyIdListValueManifestId agencyIdListValueManifestId,
                            String listId, String versionId);

    boolean hasSameNameCodeList(ReleaseId releaseId,
                                CodeListManifestId codeListManifestId,
                                String codeListName);

}
