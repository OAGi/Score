package org.oagi.score.gateway.http.api.integration_management.github.model;

import org.oagi.score.gateway.http.api.cc_management.model.CcType;
import org.oagi.score.gateway.http.api.cc_management.model.ManifestId;

import java.util.Date;

/**
 * A linked GitHub issue together with one component that it is linked to.
 *
 * @param issueId        the {@code github_issue} registry row
 * @param repoOwner      GitHub repository owner/org
 * @param repoName       GitHub repository name
 * @param issueNumber    GitHub issue number within the repository
 * @param cachedMetadata cached GitHub issue metadata JSON, or {@code null} if never synced
 * @param ccType         the component type
 * @param manifestId     the component's manifest, typed per component
 * @param name           the DEN of a Core Component, or the name of a code list / agency ID list
 * @param state          the component's state
 * @param ownerLoginId   the login id of the component's owner
 * @param releaseNum     the release of the manifest
 * @param linkedAt       when the issue was linked to the component; a release keeps the time of the link
 *                       that it copies
 */
public record GitHubIssueComponentRecord(GitHubIssueId issueId,
                                         String repoOwner,
                                         String repoName,
                                         int issueNumber,
                                         String cachedMetadata,
                                         CcType ccType,
                                         ManifestId manifestId,
                                         String name,
                                         String state,
                                         String ownerLoginId,
                                         String releaseNum,
                                         Date linkedAt) {
}
