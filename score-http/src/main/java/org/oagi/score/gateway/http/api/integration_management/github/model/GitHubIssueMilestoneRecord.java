package org.oagi.score.gateway.http.api.integration_management.github.model;

/**
 * A milestone of the issues linked to the components of a library, with how many of them there are. The
 * {@code my} counts are of the viewer's own issues.
 */
public record GitHubIssueMilestoneRecord(String title, int openCount, int closedCount,
                                         int myOpenCount, int myClosedCount) {
}
