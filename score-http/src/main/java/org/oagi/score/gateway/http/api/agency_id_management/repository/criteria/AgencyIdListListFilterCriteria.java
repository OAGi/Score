package org.oagi.score.gateway.http.api.agency_id_management.repository.criteria;

import lombok.With;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.AccessPrivilege;
import org.oagi.score.gateway.http.common.model.DateRangeCriteria;

import java.util.Collection;

public record AgencyIdListListFilterCriteria(
        LibraryId libraryId, ReleaseId releaseId,
        String name, String definition, String module,
        Boolean deprecated,
        Boolean ownedByDeveloper, Boolean newComponent,
        AccessPrivilege access,
        Collection<CcState> states,
        Collection<NamespaceId> namespaces,
        Collection<String> ownerLoginIdSet,
        Collection<String> updaterLoginIdSet,
        DateRangeCriteria lastUpdatedTimestampRange,
        // Whether the name is also searched with the terms that mean the same, such as the abbreviations of the library.
        @With boolean expandTerms) {

    /** The criteria that search the name with the terms that mean the same too. */
    public AgencyIdListListFilterCriteria(
            LibraryId libraryId,
            ReleaseId releaseId,
            String name,
            String definition,
            String module,
            Boolean deprecated,
            Boolean ownedByDeveloper,
            Boolean newComponent,
            AccessPrivilege access,
            Collection<CcState> states,
            Collection<NamespaceId> namespaces,
            Collection<String> ownerLoginIdSet,
            Collection<String> updaterLoginIdSet,
            DateRangeCriteria lastUpdatedTimestampRange) {
        this(libraryId, releaseId, name, definition, module, deprecated, ownedByDeveloper, newComponent, access, states, namespaces, ownerLoginIdSet, updaterLoginIdSet, lastUpdatedTimestampRange, true);
    }


    /**
     * The same criteria with another name filter, which is what the agency ID lists are searched by.
     */
    public AgencyIdListListFilterCriteria withName(String name) {
        return new AgencyIdListListFilterCriteria(
                libraryId, releaseId,
                name, definition, module,
                deprecated,
                ownedByDeveloper, newComponent,
                access,
                states,
                namespaces,
                ownerLoginIdSet,
                updaterLoginIdSet,
                lastUpdatedTimestampRange,
                expandTerms);
    }
}
