package org.oagi.score.gateway.http.api.code_list_management.model;

import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;

public record CodeListReleaseRef(
        CodeListManifestId codeListManifestId,
        ReleaseSummaryRecord release) {
}
