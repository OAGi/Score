package org.oagi.score.gateway.http.api.code_list_management.repository.criteria;

import lombok.With;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.AccessPrivilege;
import org.oagi.score.gateway.http.common.model.DateRangeCriteria;

import java.util.Collection;

public record CodeListListFilterCriteria(
        LibraryId libraryId, ReleaseId releaseId,
        String name, String definition, String module,
        Boolean deprecated, Boolean extensible,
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
    public CodeListListFilterCriteria(
            LibraryId libraryId,
            ReleaseId releaseId,
            String name,
            String definition,
            String module,
            Boolean deprecated,
            Boolean extensible,
            Boolean ownedByDeveloper,
            Boolean newComponent,
            AccessPrivilege access,
            Collection<CcState> states,
            Collection<NamespaceId> namespaces,
            Collection<String> ownerLoginIdSet,
            Collection<String> updaterLoginIdSet,
            DateRangeCriteria lastUpdatedTimestampRange) {
        this(libraryId, releaseId, name, definition, module, deprecated, extensible, ownedByDeveloper, newComponent, access, states, namespaces, ownerLoginIdSet, updaterLoginIdSet, lastUpdatedTimestampRange, true);
    }


    /**
     * The same criteria with another name filter, which is what the code lists are searched by.
     */
    public CodeListListFilterCriteria withName(String name) {
        return new CodeListListFilterCriteria(
                libraryId, releaseId,
                name, definition, module,
                deprecated, extensible,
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
