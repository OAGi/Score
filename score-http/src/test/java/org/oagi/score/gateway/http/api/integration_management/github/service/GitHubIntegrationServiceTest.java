package org.oagi.score.gateway.http.api.integration_management.github.service;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.integration_management.github.client.GitHubApiClient;
import org.oagi.score.gateway.http.api.integration_management.github.config.GitHubIntegrationProperties;
import org.oagi.score.gateway.http.api.integration_management.github.model.ProjectFieldOptions;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GitHubIntegrationServiceTest {

    private static final ScoreUser USER = new ScoreUser(
            new UserId(BigInteger.ONE), "user", "User", null, false, List.of());
    private static final ScoreUser OTHER_USER = new ScoreUser(
            new UserId(BigInteger.TWO), "other", "Other", null, false, List.of());

    private GitHubIntegrationService service;

    @Mock
    private GitHubIntegrationProperties properties;

    @Mock
    private ProjectFieldOptions projectFieldOptions;

    @Mock
    private GitHubApiClient gitHubApiClient;

    @Mock
    private RedisTemplate redisTemplate;

    @Mock
    private ValueOperations valueOperations;

    @Mock
    private org.springframework.data.redis.core.SetOperations setOperations;

    @BeforeEach
    void setUp() {
        service = spy(new GitHubIntegrationService());
        ReflectionTestUtils.setField(service, "properties", properties);
        ReflectionTestUtils.setField(service, "projectFieldOptions", projectFieldOptions);
        ReflectionTestUtils.setField(service, "gitHubApiClient", gitHubApiClient);
        ReflectionTestUtils.setField(service, "redisTemplate", redisTemplate);
        ReflectionTestUtils.setField(service, "objectMapper", new ObjectMapper());
        lenient().doReturn("token").when(service).getAccessToken(USER);

        lenient().when(properties.getProjectOwnerType()).thenReturn("org");
        lenient().when(properties.getProjectOwner()).thenReturn("OAGi");
        lenient().when(properties.getProjectNumber()).thenReturn(8);
        lenient().when(properties.getProjectStatusFieldName()).thenReturn("Status");
        lenient().when(projectFieldOptions.fieldOptionNames()).thenReturn(Set.of("New"));
        lenient().when(gitHubApiClient.fetchProject(eq("token"), eq("org"), eq("OAGi"), eq(8)))
                .thenReturn(new GitHubApiClient.ProjectData("project-id", "Project", List.of(
                        new GitHubApiClient.SingleSelectField("status-id", "Status", List.of(
                                new GitHubApiClient.SingleSelectOption("new-id", "New", null))))));
        lenient().when(redisTemplate.opsForSet()).thenReturn(setOperations);
    }

    @Test
    void linkingAnIssueAlreadyOnTheBoardPreservesItsCurrentFieldOption() {
        when(projectFieldOptions.getDefaultFieldOption()).thenReturn("New");
        when(gitHubApiClient.findIssueProjectItem(
                eq("token"), eq("issue-id"), eq("project-id"), eq("Status")))
                .thenReturn(new GitHubApiClient.ProjectItem("item-id", "Implementing"));

        String result = service.addIssueToProjectOnLink(
                USER, "OAGi", "oagis", 1767, "{\"nodeId\":\"issue-id\"}");

        assertThat(result).isEqualTo("Implementing");
        verify(gitHubApiClient, never()).addProjectItem(anyString(), anyString(), anyString());
        verify(gitHubApiClient, never()).setProjectItemFieldOption(
                anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void linkingAnIssueNotOnTheBoardAddsItAndSetsTheInitialFieldOption() {
        when(projectFieldOptions.getDefaultFieldOption()).thenReturn("New");
        when(gitHubApiClient.findIssueProjectItem(
                eq("token"), eq("issue-id"), eq("project-id"), eq("Status")))
                .thenReturn(null);
        when(gitHubApiClient.addProjectItem("token", "project-id", "issue-id"))
                .thenReturn("item-id");
        when(gitHubApiClient.setProjectItemFieldOption(
                "token", "project-id", "item-id", "status-id", "new-id"))
                .thenReturn(true);

        String result = service.addIssueToProjectOnLink(
                USER, "OAGi", "oagis", 1767, "{\"nodeId\":\"issue-id\"}");

        assertThat(result).isEqualTo("New");
        verify(gitHubApiClient).addProjectItem("token", "project-id", "issue-id");
        verify(gitHubApiClient).setProjectItemFieldOption(
                "token", "project-id", "item-id", "status-id", "new-id");
    }

    @Test
    void aFailedBoardLookupLeavesTheCardAsItIs() {
        when(projectFieldOptions.getDefaultFieldOption()).thenReturn("New");
        when(gitHubApiClient.findIssueProjectItem(
                eq("token"), eq("issue-id"), eq("project-id"), eq("Status")))
                .thenThrow(new IllegalStateException("query failed"));

        String result = service.addIssueToProjectOnLink(
                USER, "OAGi", "oagis", 1767, "{\"nodeId\":\"issue-id\"}");

        assertThat(result).isNull();
        verify(gitHubApiClient, never()).addProjectItem(anyString(), anyString(), anyString());
        verify(gitHubApiClient, never()).setProjectItemFieldOption(
                anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void normalFieldOptionMovesStillUpdateAnExistingBoardCard() {
        when(gitHubApiClient.findIssueProjectItem(
                eq("token"), eq("issue-id"), eq("project-id"), eq("Status")))
                .thenReturn(new GitHubApiClient.ProjectItem("item-id", "Implementing"));
        when(gitHubApiClient.setProjectItemFieldOption(
                "token", "project-id", "item-id", "status-id", "new-id"))
                .thenReturn(true);

        String result = service.moveIssueToFieldOption(
                USER, "OAGi", "oagis", 1767, "{\"nodeId\":\"issue-id\"}", "New");

        assertThat(result).isEqualTo("New");
        verify(gitHubApiClient).setProjectItemFieldOption(
                "token", "project-id", "item-id", "status-id", "new-id");
    }

    // --- returnUrl validation (open redirect after the OAuth callback) ---

    @Test
    void beginConnectStoresAnOffSiteReturnUrlAsEmpty() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(properties.getWebBaseUrl()).thenReturn("http://localhost:4200");
        when(properties.getAuthorizationUri()).thenReturn("https://github.com/login/oauth/authorize");
        when(properties.getClientId()).thenReturn("client-id");
        when(properties.getRedirectUri()).thenReturn("http://localhost:4200/api/integration/github/callback");
        when(properties.getEffectiveScope()).thenReturn("repo");

        service.beginConnect(USER, "https://evil.example/login");

        ArgumentCaptor<Map> captor = ArgumentCaptor.forClass(Map.class);
        verify(valueOperations).set(anyString(), captor.capture(), any(Duration.class));
        assertThat(captor.getValue().get("returnUrl")).isEqualTo("");
    }

    @Test
    void beginConnectStoresASameOriginReturnUrlAsIs() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(properties.getAuthorizationUri()).thenReturn("https://github.com/login/oauth/authorize");
        when(properties.getClientId()).thenReturn("client-id");
        when(properties.getRedirectUri()).thenReturn("http://localhost:4200/api/integration/github/callback");
        when(properties.getEffectiveScope()).thenReturn("repo");

        service.beginConnect(USER, "/bie/express?manifestId=42");

        ArgumentCaptor<Map> captor = ArgumentCaptor.forClass(Map.class);
        verify(valueOperations).set(anyString(), captor.capture(), any(Duration.class));
        assertThat(captor.getValue().get("returnUrl")).isEqualTo("/bie/express?manifestId=42");
    }

    @Test
    void beginConnectStoresAnAbsoluteSameOriginReturnUrlAsIs() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(properties.getWebBaseUrl()).thenReturn("http://localhost:4200");
        when(properties.getAuthorizationUri()).thenReturn("https://github.com/login/oauth/authorize");
        when(properties.getClientId()).thenReturn("client-id");
        when(properties.getRedirectUri()).thenReturn("http://localhost:4200/api/integration/github/callback");
        when(properties.getEffectiveScope()).thenReturn("repo");

        service.beginConnect(USER, "http://localhost:4200/bie/express?manifestId=42");

        ArgumentCaptor<Map> captor = ArgumentCaptor.forClass(Map.class);
        verify(valueOperations).set(anyString(), captor.capture(), any(Duration.class));
        assertThat(captor.getValue().get("returnUrl")).isEqualTo("http://localhost:4200/bie/express?manifestId=42");
    }

    @Test
    void completeConnectFallsBackToEmptyWhenTheStoredReturnUrlIsOffSite() {
        Map<String, String> handoffData = new HashMap<>();
        handoffData.put("code", "code");
        handoffData.put("state", "abc");
        Map<String, String> stateData = new HashMap<>();
        stateData.put("userId", "1");
        stateData.put("returnUrl", "https://evil.example/login");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.getAndDelete("score:integration:github:handoff:tok")).thenReturn(handoffData);
        when(valueOperations.getAndDelete("score:integration:github:state:abc")).thenReturn(stateData);
        when(properties.getWebBaseUrl()).thenReturn("http://localhost:4200");
        when(gitHubApiClient.exchangeOAuthCode("code", "abc"))
                .thenReturn(new GitHubApiClient.OAuthToken("access-token", "repo"));
        when(gitHubApiClient.fetchLogin("access-token")).thenReturn("octocat");

        GitHubIntegrationService.CompleteConnectResult result = service.completeConnect(USER, "tok");

        assertThat(result.status()).isEqualTo(GitHubIntegrationService.CompleteConnectStatus.SUCCESS);
        assertThat(result.returnUrl()).isEmpty();
    }

    // --- two-step SPA handoff ---

    @Test
    void createCallbackHandoffStoresCodeAndStateAndRedirectsToSpaWithoutExchangingCode() {
        when(properties.getWebBaseUrl()).thenReturn("https://score.example.org");
        when(redisTemplate.hasKey("score:integration:github:state:state-123")).thenReturn(true);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        String redirectUrl = service.createCallbackHandoff("gh-code-secret", "state-123");

        assertThat(redirectUrl).startsWith("https://score.example.org/integration/github/callback?handoff=");
        assertThat(redirectUrl).doesNotContain("gh-code-secret");
        assertThat(redirectUrl).doesNotContain("state-123");

        String handoffToken = redirectUrl.substring(redirectUrl.indexOf("handoff=") + "handoff=".length());
        assertThat(handoffToken).isNotBlank();

        ArgumentCaptor<Map> dataCaptor = ArgumentCaptor.forClass(Map.class);
        verify(valueOperations).set(
                eq("score:integration:github:handoff:" + handoffToken),
                dataCaptor.capture(),
                eq(Duration.ofSeconds(60)));
        assertThat(dataCaptor.getValue().get("code")).isEqualTo("gh-code-secret");
        assertThat(dataCaptor.getValue().get("state")).isEqualTo("state-123");

        verify(gitHubApiClient, never()).exchangeOAuthCode(anyString(), anyString());
        verify(gitHubApiClient, never()).fetchLogin(anyString());
        verify(redisTemplate, never()).delete("score:integration:github:state:state-123");
    }

    @Test
    void createCallbackHandoffReturnsNullWhenStateDoesNotExist() {
        when(properties.getWebBaseUrl()).thenReturn("https://score.example.org");
        when(redisTemplate.hasKey("score:integration:github:state:missing")).thenReturn(false);

        String redirectUrl = service.createCallbackHandoff("gh-code", "missing");

        assertThat(redirectUrl).isNull();
        verify(valueOperations, never()).set(anyString(), any(), any(Duration.class));
        verify(gitHubApiClient, never()).exchangeOAuthCode(anyString(), anyString());
    }

    @Test
    void completeConnectWithMatchingUserExchangesCodeStoresTokenAndReturnsSafeReturnUrl() {
        Map<String, String> handoffData = new HashMap<>();
        handoffData.put("code", "gh-code");
        handoffData.put("state", "state-1");
        Map<String, String> stateData = new HashMap<>();
        stateData.put("userId", "1");
        stateData.put("returnUrl", "/core_component/acc/42");

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.getAndDelete("score:integration:github:handoff:h1")).thenReturn(handoffData);
        when(valueOperations.getAndDelete("score:integration:github:state:state-1")).thenReturn(stateData);
        when(gitHubApiClient.exchangeOAuthCode("gh-code", "state-1"))
                .thenReturn(new GitHubApiClient.OAuthToken("gho_secret", "repo,project"));
        when(gitHubApiClient.fetchLogin("gho_secret")).thenReturn("octocat");

        GitHubIntegrationService.CompleteConnectResult result = service.completeConnect(USER, "h1");

        assertThat(result.status()).isEqualTo(GitHubIntegrationService.CompleteConnectStatus.SUCCESS);
        assertThat(result.returnUrl()).isEqualTo("/core_component/acc/42");
        verify(gitHubApiClient).exchangeOAuthCode("gh-code", "state-1");
        verify(valueOperations).set("score:integration:github:token:1", "gho_secret");
        verify(valueOperations).set("score:integration:github:login:1", "octocat");
        verify(valueOperations).set("score:integration:github:scope:1", "repo,project");
        verify(setOperations).add("score:integration:github:connected-users", "1");
    }

    @Test
    void completeConnectWithMismatchedUserRejectsDeletesStateAndNeverExchangesCode() {
        Map<String, String> handoffData = new HashMap<>();
        handoffData.put("code", "attacker-code");
        handoffData.put("state", "victim-state");
        Map<String, String> stateData = new HashMap<>();
        stateData.put("userId", "1");
        stateData.put("returnUrl", "/core_component/acc/42");

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.getAndDelete("score:integration:github:handoff:h-mismatch")).thenReturn(handoffData);
        when(valueOperations.getAndDelete("score:integration:github:state:victim-state")).thenReturn(stateData);

        GitHubIntegrationService.CompleteConnectResult result = service.completeConnect(OTHER_USER, "h-mismatch");

        assertThat(result.status()).isEqualTo(GitHubIntegrationService.CompleteConnectStatus.USER_MISMATCH);
        assertThat(result.returnUrl()).isNull();
        verify(valueOperations).getAndDelete("score:integration:github:handoff:h-mismatch");
        verify(valueOperations).getAndDelete("score:integration:github:state:victim-state");
        verify(gitHubApiClient, never()).exchangeOAuthCode(anyString(), anyString());
        verify(gitHubApiClient, never()).fetchLogin(anyString());
        verify(valueOperations, never()).set(anyString(), any());
        verify(setOperations, never()).add(anyString(), any());
    }

    @Test
    void completeConnectWithExpiredMissingOrReplayedHandoffRejectsWithoutExchangingCode() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.getAndDelete("score:integration:github:handoff:expired")).thenReturn(null);

        assertThat(service.completeConnect(USER, null).status())
                .isEqualTo(GitHubIntegrationService.CompleteConnectStatus.INVALID_HANDOFF);
        assertThat(service.completeConnect(USER, "   ").status())
                .isEqualTo(GitHubIntegrationService.CompleteConnectStatus.INVALID_HANDOFF);
        assertThat(service.completeConnect(USER, "expired").status())
                .isEqualTo(GitHubIntegrationService.CompleteConnectStatus.INVALID_HANDOFF);

        verify(gitHubApiClient, never()).exchangeOAuthCode(anyString(), anyString());
    }

    @Test
    void completeConnectWithMissingStateRejectsWithoutExchangingCode() {
        Map<String, String> handoffData = new HashMap<>();
        handoffData.put("code", "gh-code");
        handoffData.put("state", "expired-state");

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.getAndDelete("score:integration:github:handoff:h-nostate")).thenReturn(handoffData);
        when(valueOperations.getAndDelete("score:integration:github:state:expired-state")).thenReturn(null);

        GitHubIntegrationService.CompleteConnectResult result = service.completeConnect(USER, "h-nostate");

        assertThat(result.status()).isEqualTo(GitHubIntegrationService.CompleteConnectStatus.INVALID_HANDOFF);
        verify(gitHubApiClient, never()).exchangeOAuthCode(anyString(), anyString());
    }
}
