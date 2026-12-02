package org.oagi.score.gateway.http.api.integration_management.github.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.integration_management.github.service.GitHubIntegrationService;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GitHubIntegrationControllerTest {

    private static final ScoreUser USER = new ScoreUser(
            new UserId(BigInteger.ONE), "alice", "Alice", null, false, List.of());

    private GitHubIntegrationController controller;

    @Mock
    private GitHubIntegrationService service;

    @Mock
    private SessionService sessionService;

    @Mock
    private AuthenticatedPrincipal principal;

    @BeforeEach
    void setUp() {
        controller = new GitHubIntegrationController();
        ReflectionTestUtils.setField(controller, "service", service);
        ReflectionTestUtils.setField(controller, "sessionService", sessionService);
    }

    @Test
    void callbackRedirectsToSpaHandoffUrlWhenCodeAndStateAreValid() throws Exception {
        String handoffUrl = "https://score.example.org/integration/github/callback?handoff=tok123";
        when(service.createCallbackHandoff("gh-code", "st-1")).thenReturn(handoffUrl);

        MockHttpServletResponse response = new MockHttpServletResponse();
        controller.callback("gh-code", "st-1", response);

        assertThat(response.getRedirectedUrl()).isEqualTo(handoffUrl);
    }

    @Test
    void callbackRedirectsToWebBaseUrlWhenCodeOrStateIsMissingOrInvalid() throws Exception {
        when(service.getWebBaseUrl()).thenReturn("https://score.example.org");
        when(service.createCallbackHandoff("gh-code", "unknown")).thenReturn(null);

        MockHttpServletResponse missingCode = new MockHttpServletResponse();
        controller.callback(null, "st-1", missingCode);
        assertThat(missingCode.getRedirectedUrl()).isEqualTo("https://score.example.org");

        MockHttpServletResponse unknownState = new MockHttpServletResponse();
        controller.callback("gh-code", "unknown", unknownState);
        assertThat(unknownState.getRedirectedUrl()).isEqualTo("https://score.example.org");

        verify(service, never()).createCallbackHandoff(null, "st-1");
    }

    @Test
    void completeReturnsOkWithReturnUrlOnSuccess() {
        when(sessionService.asScoreUser(principal)).thenReturn(USER);
        when(service.completeConnect(USER, "tok123"))
                .thenReturn(new GitHubIntegrationService.CompleteConnectResult(
                        GitHubIntegrationService.CompleteConnectStatus.SUCCESS, "/core_component/acc/5"));

        ResponseEntity<GitHubIntegrationController.CompleteConnectResponse> response =
                controller.complete(principal, new GitHubIntegrationController.CompleteConnectRequest("tok123"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().returnUrl()).isEqualTo("/core_component/acc/5");
    }

    @Test
    void completeReturnsForbiddenOnUserMismatch() {
        when(sessionService.asScoreUser(principal)).thenReturn(USER);
        when(service.completeConnect(USER, "tok-other"))
                .thenReturn(new GitHubIntegrationService.CompleteConnectResult(
                        GitHubIntegrationService.CompleteConnectStatus.USER_MISMATCH, null));

        ResponseEntity<GitHubIntegrationController.CompleteConnectResponse> response =
                controller.complete(principal, new GitHubIntegrationController.CompleteConnectRequest("tok-other"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isNull();
    }

    @Test
    void completeReturnsBadRequestOnInvalidOrExpiredHandoff() {
        when(sessionService.asScoreUser(principal)).thenReturn(USER);
        when(service.completeConnect(USER, "expired"))
                .thenReturn(new GitHubIntegrationService.CompleteConnectResult(
                        GitHubIntegrationService.CompleteConnectStatus.INVALID_HANDOFF, null));

        ResponseEntity<GitHubIntegrationController.CompleteConnectResponse> response =
                controller.complete(principal, new GitHubIntegrationController.CompleteConnectRequest("expired"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNull();
    }

    @Test
    void completeReturnsBadRequestWhenBodyIsNull() {
        when(sessionService.asScoreUser(principal)).thenReturn(USER);
        when(service.completeConnect(USER, null))
                .thenReturn(new GitHubIntegrationService.CompleteConnectResult(
                        GitHubIntegrationService.CompleteConnectStatus.INVALID_HANDOFF, null));

        ResponseEntity<GitHubIntegrationController.CompleteConnectResponse> response =
                controller.complete(principal, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
