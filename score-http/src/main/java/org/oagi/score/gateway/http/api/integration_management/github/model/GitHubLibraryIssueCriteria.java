package org.oagi.score.gateway.http.api.integration_management.github.model;

import org.oagi.score.gateway.http.api.library_management.model.LibraryId;

/**
 * Which of the issues linked to the components of a library to read.
 *
 * @param libraryId   the library
 * @param milestone   the title of the milestone, as {@link GitHubIssueMilestoneRecord#title()} has it
 * @param closed      the closed issues, or else the open ones
 * @param mine        only the viewer's own issues
 * @param githubLogin the viewer's connected GitHub account, or {@code null}
 */
public record GitHubLibraryIssueCriteria(LibraryId libraryId, String milestone, boolean closed, boolean mine,
                                         String githubLogin) {
}
