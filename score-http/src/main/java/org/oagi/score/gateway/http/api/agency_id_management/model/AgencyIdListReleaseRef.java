package org.oagi.score.gateway.http.api.agency_id_management.model;

import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;

public record AgencyIdListReleaseRef(
        AgencyIdListManifestId agencyIdListManifestId,
        ReleaseSummaryRecord release) {
}
