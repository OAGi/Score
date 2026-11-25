package org.oagi.score.gateway.http.api.integration_management.github.service;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.cc_management.model.CcType;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.integration_management.github.config.GitHubIntegrationProperties;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueComponentRecord;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueId;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubLibraryIssueCriteria;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.api.integration_management.github.repository.GitHubIssueLinkQueryRepository;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class GitHubIssueLinkServiceLibraryIssuesTest {

    private static final LibraryId LIBRARY_ID = new LibraryId(BigInteger.valueOf(3));

    private GitHubIssueLinkService service;
    private GitHubIntegrationProperties properties;
    private GitHubIntegrationService integrationService;
    private GitHubIssueLinkQueryRepository query;
    private ScoreUser requester;

    @BeforeEach
    void setUp() {
        service = new GitHubIssueLinkService();
        properties = mock(GitHubIntegrationProperties.class);
        integrationService = mock(GitHubIntegrationService.class);
        query = mock(GitHubIssueLinkQueryRepository.class);
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.gitHubIssueLinkQueryRepository(any())).thenReturn(query);
        ReflectionTestUtils.setField(service, "objectMapper", new ObjectMapper());
        ReflectionTestUtils.setField(service, "properties", properties);
        ReflectionTestUtils.setField(service, "integrationService", integrationService);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        requester = new ScoreUser(new UserId(BigInteger.valueOf(42)), "tester", "Tester",
                "tester@example.com", true, List.of(ScoreRole.DEVELOPER));
        when(integrationService.isConfigured()).thenReturn(true);
    }

    private static GitHubIssueComponentRecord link(int issue, CcType ccType, int manifestId, String metadata) {
        // A later manifest id stands for a later link.
        Date linkedAt = new Date(manifestId * 1000L);
        return new GitHubIssueComponentRecord(new GitHubIssueId(BigInteger.valueOf(issue)), "OAGi", "oagis", issue,
                metadata, ccType, ccType == CcType.ACC ? new AccManifestId(BigInteger.valueOf(manifestId))
                : new BccpManifestId(BigInteger.valueOf(manifestId)), "name", "Draft", "owner", "Working", linkedAt);
    }

    private static final PageRequest PAGE = new PageRequest(0, 10, List.of());

    private static GitHubIssueId id(int issue) {
        return new GitHubIssueId(BigInteger.valueOf(issue));
    }

    /** The page has these issues, out of {@code count}; their links are read for them alone. */
    private void page(int count, List<Integer> issues, GitHubIssueComponentRecord... links) {
        List<GitHubIssueId> ids = issues.stream().map(GitHubIssueLinkServiceLibraryIssuesTest::id).toList();
        when(query.getLinkedIssueIds(any(), any())).thenReturn(new ResultAndCount<>(ids, count));
        when(query.getLinkedComponents(LIBRARY_ID, ids)).thenReturn(List.of(links));
    }

    private ResultAndCount<GitHubIssueLinkService.LibraryIssue> read() {
        return service.getLibraryIssues(requester, LIBRARY_ID, "10.13.4", false, false, PAGE);
    }

    @Test
    void listsTheIssuesOfThePageInItsOrderWithTheirComponentsWithoutAGitHubConnection() {
        String metadata = """
                {"title":"Ethnic Code","state":"open","milestone":{"title":"10.13.4","state":"open"},
                 "assignees":[{"login":"michaelfigura"}]}""";
        // The links come by component type, not in the order of the page.
        page(12, List.of(1175, 1097), link(1097, CcType.ACC, 1, null), link(1175, CcType.ACC, 4902, metadata),
                link(1175, CcType.BCCP, 194197, metadata));

        ResultAndCount<GitHubIssueLinkService.LibraryIssue> result = read();

        assertEquals(12, result.count());
        List<GitHubIssueLinkService.LibraryIssue> libraryIssues = result.result();
        assertEquals(List.of(1175, 1097), libraryIssues.stream().map(t -> t.issue().issueNumber()).toList());
        assertEquals("10.13.4", libraryIssues.get(0).issue().milestone().title());
        assertEquals(List.of("ACC", "BCCP"), libraryIssues.get(0).components().stream().map(c -> c.ccType()).toList());
        assertEquals(new Date(194197 * 1000L), libraryIssues.get(0).linkedAt());
        // An issue that was never synced is still listed, with its address.
        assertNull(libraryIssues.get(1).issue().title());
        assertEquals("https://github.com/OAGi/oagis/issues/1097", libraryIssues.get(1).issue().htmlUrl());
        verify(query).getLinkedIssueIds(new GitHubLibraryIssueCriteria(LIBRARY_ID, "10.13.4", false, false, null), PAGE);
        verify(integrationService, never()).getAccessToken(any());
    }

    @Test
    void countsTheConnectedGitHubAccountAsTheRequestersOwn() {
        when(integrationService.isConnected(requester)).thenReturn(true);
        when(integrationService.getLogin(requester)).thenReturn("octocat");
        page(0, List.of());

        service.getLibraryIssues(requester, LIBRARY_ID, "10.13.4", true, true, PAGE);
        service.getLibraryMilestones(requester, LIBRARY_ID);

        verify(query).getLinkedIssueIds(
                new GitHubLibraryIssueCriteria(LIBRARY_ID, "10.13.4", true, true, "octocat"), PAGE);
        verify(query).getLinkedMilestones(LIBRARY_ID, "octocat");
    }

    @Test
    void leavesOutAnIssueThatLostItsLinksAfterThePageWasRead() {
        page(2, List.of(1175, 1097), link(1097, CcType.ACC, 1, null));

        assertEquals(List.of(1097), read().result().stream().map(t -> t.issue().issueNumber()).toList());
    }

    @Test
    void rejectsAPageThatIsOutOfRange() {
        for (PageRequest pageRequest : List.of(new PageRequest(-1, 10, List.of()), new PageRequest(0, 0, List.of()),
                new PageRequest(0, 1001, List.of()))) {
            assertThrows(IllegalArgumentException.class, () -> service.getLibraryIssues(
                    requester, LIBRARY_ID, "10.13.4", false, false, pageRequest));
        }
        verifyNoInteractions(query);
    }

    @Test
    void tellsWhetherAnIssueIsOfTheDefaultRepository() {
        page(1, List.of(1175), link(1175, CcType.ACC, 4902, null));

        when(properties.getDefaultRepoOwner()).thenReturn("oagi");
        when(properties.getDefaultRepoName()).thenReturn("OAGIS");
        assertTrue(read().result().get(0).defaultRepository());

        when(properties.getDefaultRepoName()).thenReturn("Score");
        assertFalse(read().result().get(0).defaultRepository());

        // No default repository is set, or its address cannot be read.
        when(properties.getDefaultRepoOwner()).thenReturn(null);
        when(properties.getDefaultRepoName()).thenReturn(null);
        assertFalse(read().result().get(0).defaultRepository());
    }

    @Test
    void isEmptyWhileTheIntegrationIsOff() {
        when(integrationService.isConfigured()).thenReturn(false);

        assertTrue(read().result().isEmpty());
        assertTrue(service.getLibraryMilestones(requester, LIBRARY_ID).isEmpty());
        verifyNoInteractions(query);
    }
}
