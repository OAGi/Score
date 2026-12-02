package org.oagi.score.gateway.http.api.integration_management.github.controller;

import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueMilestoneRecord;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.PageResponse;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import tools.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.CcType;
import org.oagi.score.gateway.http.api.cc_management.model.ManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.api.integration_management.github.handler.GitHubWebhookEventDispatcher;
import org.oagi.score.gateway.http.api.integration_management.github.model.ProjectFieldOptions;
import org.oagi.score.gateway.http.api.integration_management.github.service.GitHubIntegrationService;
import org.oagi.score.gateway.http.api.integration_management.github.service.GitHubIssueLinkService;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import static org.oagi.score.gateway.http.common.util.ControllerUtils.pageRequest;
import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.springframework.util.StringUtils.hasText;

/**
 * Per-user GitHub connection endpoints (issue #1533).
 * Reached by the SPA as /api/integration/github/* (the dev proxy / gateway strips the /api prefix).
 * The /callback endpoint is permitAll (see SecurityConfiguration) and only issues a short-lived
 * single-use handoff token to the SPA; the authenticated /complete endpoint verifies the signed-in
 * user matches the initiating user before exchanging the OAuth code.
 */
@RestController
@Tag(name = "Integration - GitHub", description = "Per-user GitHub account connection")
@RequestMapping("/integration/github")
public class GitHubIntegrationController {

    /** Component types for which GitHub issue linking is implemented. */
    private static final Set<CcType> SUPPORTED_TYPES = EnumSet.of(
            CcType.ACC, CcType.ASCCP, CcType.BCCP, CcType.DT, CcType.CODE_LIST, CcType.AGENCY_ID_LIST);

    @Autowired
    private GitHubIntegrationService service;

    @Autowired
    private ProjectFieldOptions projectFieldOptions;

    @Autowired
    private GitHubIssueLinkService issueLinkService;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private GitHubWebhookEventDispatcher webhookEventDispatcher;

    @Autowired
    private ObjectMapper objectMapper;

    public record GitHubStatusResponse(boolean enabled, boolean connected, String login,
                                       boolean projectSyncAvailable, Map<String, String> fieldOptionByState,
                                       String defaultFieldOption) {
    }

    /**
     * The project board's fieldOption field for the state-change dialog's override dropdown: the owning
     * project's title, the field name, and its options (each with the GitHub color used on the board).
     */
    public record ProjectFieldResponse(String projectTitle, String name, List<ProjectFieldOption> options) {
    }

    /** One option of the board's fieldOption field: name + GitHub color enum (GRAY/BLUE/.../PURPLE; may be null). */
    public record ProjectFieldOption(String name, String color) {
    }

    /** One issue to fetch board status for (the dialog passes the linked issues' coordinates). */
    public record ProjectAccessRequestItem(String owner, String repo, Integer number) {
    }

    public record LinkIssueRequest(String ccType, BigInteger manifestId, Integer issueNumber,
                                   String repoOwner, String repoName) {
    }

    public record IssueLookupRequestItem(String ccType, BigInteger manifestId) {
    }

    public record IssueLookupResponseItem(String ccType, BigInteger manifestId,
                                          List<GitHubIssueLinkService.LinkedIssue> issues) {
    }

    public record CompleteConnectRequest(String handoff) {
    }

    public record CompleteConnectResponse(String returnUrl) {
    }

    /** Parses a request component type into a supported {@link CcType}; the type is required. */
    private static CcType ccType(String type) {
        if (!hasText(type)) {
            throw new IllegalArgumentException("A component type (ccType) is required.");
        }
        CcType ccType;
        try {
            ccType = CcType.valueOf(type.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            ccType = null;
        }
        if (ccType == null || !SUPPORTED_TYPES.contains(ccType)) {
            // IllegalArgumentException so a bad client-supplied type maps to 400, not a 500.
            throw new IllegalArgumentException("Unsupported component type for GitHub issue linking: " + type);
        }
        return ccType;
    }

    /** Casts a raw manifest id to the typed {@link ManifestId} matching the component type. */
    private static ManifestId manifestId(CcType ccType, BigInteger value) {
        if (value == null) {
            throw new IllegalArgumentException("A manifestId is required.");
        }
        return switch (ccType) {
            case ACC -> new AccManifestId(value);
            case ASCCP -> new AsccpManifestId(value);
            case BCCP -> new BccpManifestId(value);
            case DT -> new DtManifestId(value);
            case CODE_LIST -> new CodeListManifestId(value);
            case AGENCY_ID_LIST -> new AgencyIdListManifestId(value);
            default -> throw new UnsupportedOperationException(
                    "Unsupported component type for GitHub issue linking: " + ccType);
        };
    }

    /** Whether the integration is available and whether the current user is connected. */
    @GetMapping("/status")
    public GitHubStatusResponse status(@AuthenticationPrincipal AuthenticatedPrincipal user) {
        ScoreUser requester = sessionService.asScoreUser(user);
        // The fieldOption map is the configured CcState -> fieldOption mapping (ProjectFieldOptions); the dialog reads it so
        // the fieldOption preview never drifts from the backend. Harmless to send even when the integration is off.
        Map<String, String> fieldOptionByState = projectFieldOptions.stateFieldOptionNames();
        String defaultFieldOption = projectFieldOptions.getDefaultFieldOption();
        if (!service.isConfigured()) {
            return new GitHubStatusResponse(false, false, null, false, fieldOptionByState, defaultFieldOption);
        }
        boolean connected = service.isConnected(requester);
        return new GitHubStatusResponse(true, connected,
                connected ? service.getLogin(requester) : null,
                service.isProjectSyncAvailable(requester), fieldOptionByState, defaultFieldOption);
    }

    /**
     * The project board's fieldOption (single-select) field name + all option names, for the state-change
     * dialog's fieldOption-override dropdown (issue #1533, Feature 2). Hits GitHub's GraphQL API (cached
     * in-process server-side), so it is a SEPARATE endpoint the dialog calls on demand — never folded
     * into the cheap, frequently-polled {@code /status}. Returns empty options when fieldOption sync is not
     * available for this user (not connected / no project scope / not configured) or the field cannot
     * be resolved, so the dialog simply shows the plain transition without a dropdown.
     */
    @GetMapping("/project-field")
    public ProjectFieldResponse projectField(@AuthenticationPrincipal AuthenticatedPrincipal user) {
        ScoreUser requester = sessionService.asScoreUser(user);
        if (!service.isProjectSyncAvailable(requester)) {
            return new ProjectFieldResponse(null, null, List.of());
        }
        GitHubIntegrationService.ProjectField field = service.getProjectField(requester);
        if (field == null) {
            return new ProjectFieldResponse(null, null, List.of());
        }
        List<ProjectFieldOption> options = field.options().stream()
                .map(o -> new ProjectFieldOption(o.name(), o.color()))
                .toList();
        return new ProjectFieldResponse(field.projectTitle(), field.name(), options);
    }

    /** The milestones of the GitHub issues linked to the components of a library, for the Home page. */
    @GetMapping("/library-issues/milestones")
    public List<GitHubIssueMilestoneRecord> libraryMilestones(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestParam(name = "libraryId") LibraryId libraryId) {
        return issueLinkService.getLibraryMilestones(sessionService.asScoreUser(user), libraryId);
    }

    /** One page of the GitHub issues of a milestone that are linked to the components of a library. */
    @GetMapping("/library-issues")
    public PageResponse<GitHubIssueLinkService.LibraryIssue> libraryIssues(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestParam(name = "libraryId") LibraryId libraryId,
            @RequestParam(name = "milestone") String milestone,
            @RequestParam(name = "state", defaultValue = "open") String state,
            @RequestParam(name = "mine", defaultValue = "false") boolean mine,
            @RequestParam(name = "sortActive", defaultValue = "linkedAt") String sortActive,
            @RequestParam(name = "sortDirection", defaultValue = "desc") String sortDirection,
            @RequestParam(name = "pageIndex", defaultValue = "0") Integer pageIndex,
            @RequestParam(name = "pageSize", defaultValue = "10") Integer pageSize) {
        PageRequest pageRequest = pageRequest(pageIndex, pageSize, sortActive, sortDirection);
        ResultAndCount<GitHubIssueLinkService.LibraryIssue> issues = issueLinkService.getLibraryIssues(
                sessionService.asScoreUser(user), libraryId, milestone, "closed".equalsIgnoreCase(state), mine,
                pageRequest);
        return new PageResponse<>(issues.result(), pageRequest.pageIndex(), pageRequest.pageSize(), issues.count());
    }

    /** Starts the OAuth authorization-code flow (full-page redirect to GitHub). */
    @GetMapping("/connect")
    public void connect(@AuthenticationPrincipal AuthenticatedPrincipal user,
                        @RequestParam(name = "returnUrl", required = false) String returnUrl,
                        HttpServletResponse response) throws IOException {
        ScoreUser requester = sessionService.asScoreUser(user);
        if (!service.isConfigured()) {
            response.sendRedirect(service.getWebBaseUrl());
            return;
        }
        response.sendRedirect(service.beginConnect(requester, returnUrl));
    }

    /**
     * OAuth callback (permitAll): validates that {@code state} exists in Redis, stores a short-lived
     * single-use handoff token, and redirects the browser to the SPA callback route without exchanging
     * the authorization code or exposing {@code code}/{@code state} in the SPA URL.
     */
    @GetMapping("/callback")
    public void callback(@RequestParam(name = "code", required = false) String code,
                         @RequestParam(name = "state", required = false) String state,
                         HttpServletResponse response) throws IOException {
        String redirectUrl = null;
        if (hasText(code) && hasText(state)) {
            redirectUrl = service.createCallbackHandoff(code, state);
        }
        response.sendRedirect(hasText(redirectUrl) ? redirectUrl : service.getWebBaseUrl());
    }

    /**
     * Completes the OAuth connection for the authenticated user by consuming the single-use handoff token
     * issued by {@link #callback}, verifying that the authenticated user matches the initiating user
     * before exchanging the OAuth code, and returning the validated {@code returnUrl}.
     */
    @PostMapping("/complete")
    public ResponseEntity<CompleteConnectResponse> complete(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestBody(required = false) CompleteConnectRequest request) {
        ScoreUser requester = sessionService.asScoreUser(user);
        String handoff = (request == null) ? null : request.handoff();
        GitHubIntegrationService.CompleteConnectResult result = service.completeConnect(requester, handoff);
        return switch (result.status()) {
            case SUCCESS -> ResponseEntity.ok(new CompleteConnectResponse(result.returnUrl()));
            case USER_MISMATCH -> ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            case INVALID_HANDOFF, TOKEN_EXCHANGE_FAILED -> ResponseEntity.badRequest().build();
        };
    }

    /** Disconnects the current user's GitHub account. */
    @DeleteMapping("/connection")
    public void disconnect(@AuthenticationPrincipal AuthenticatedPrincipal user) {
        service.disconnect(sessionService.asScoreUser(user));
    }

    /**
     * The connected user's access to the configured project board, for the state-change dialog (issue
     * #1533): per issue, whether its repository is accessible (a prerequisite for posting a comment);
     * board-wide, whether the user can READ the board and a best-effort proxy for whether they can WRITE
     * it. The dialog passes the linked issues' coordinates (owner/repo/number) and uses this to drive its
     * permission warnings. Each issue's CURRENT board fieldOption is intentionally NOT fetched (it pages
     * projectItems on GitHub and is slow). Hits GitHub per issue, so it is on demand — never folded into
     * {@code /status}. Best-effort throughout.
     */
    @PostMapping("/issues/project-access-status")
    public GitHubIntegrationService.ProjectAccessStatus projectAccessStatus(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestBody(required = false) List<ProjectAccessRequestItem> request) {
        ScoreUser requester = sessionService.asScoreUser(user);
        List<GitHubIntegrationService.IssueRef> refs = new ArrayList<>();
        if (request != null) {
            for (ProjectAccessRequestItem item : request) {
                if (item != null && hasText(item.owner()) && hasText(item.repo()) && item.number() != null) {
                    refs.add(new GitHubIntegrationService.IssueRef(item.owner(), item.repo(), item.number()));
                }
            }
        }
        return service.getProjectAccessStatus(requester, refs);
    }

    /**
     * Lists GitHub issues linked to a component (ACC/ASCCP/BCCP/DT/code list/agency ID list), refreshed
     * from GitHub on the fly using a per-issue conditional request (ETag / If-None-Match) so the response
     * reflects the latest title/state/label/... without a page reload. Unchanged issues return 304 (cheap
     * and rate-limit-free), so this stays fast; if the viewer is not connected to GitHub the cached values
     * are returned. (The webhook also keeps the cache fresh for everyone.)
     */
    @GetMapping("/issues")
    public List<GitHubIssueLinkService.LinkedIssue> listIssues(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestParam(name = "ccType") String ccType,
            @RequestParam(name = "manifestId") BigInteger manifestId) {
        ScoreUser requester = sessionService.asScoreUser(user);
        CcType type = ccType(ccType);
        ManifestId mid = manifestId(type, manifestId);
        return issueLinkService.refreshFor(requester, type, mid);
    }

    /**
     * Batch lookup of the GitHub issues linked to each given component, for the state-change
     * confirmation dialog (issue #1533, sub-task 5). Open to any authenticated user — no owner or
     * WIP requirement, since anyone allowed to change a state may see what would be posted — and
     * strictly cache-only: the linked-issue metadata is read from the DB as-is, never refreshed
     * from the GitHub API, so a many-component dialog opens fast and burns no rate limit. Each
     * response item echoes its request coordinates and carries the same {@code LinkedIssue} shape
     * as {@code GET /issues}. Item failures are per-item — one unresolvable entry (unsupported
     * type, missing id) answers with an empty issue list instead of failing the whole batch and
     * hiding every other target's issues.
     */
    @PostMapping("/issues/lookup")
    public List<IssueLookupResponseItem> lookupIssues(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestBody(required = false) List<IssueLookupRequestItem> request) {
        if (request == null || request.isEmpty()) {
            return List.of();
        }
        ScoreUser requester = sessionService.asScoreUser(user);
        List<IssueLookupResponseItem> response = new ArrayList<>(request.size());
        for (IssueLookupRequestItem item : request) {
            if (item == null) {
                continue;
            }
            List<GitHubIssueLinkService.LinkedIssue> issues;
            try {
                CcType type = ccType(item.ccType());
                issues = issueLinkService.listFor(requester, type, manifestId(type, item.manifestId()));
            } catch (IllegalArgumentException e) {
                issues = List.of();
            }
            response.add(new IssueLookupResponseItem(item.ccType(), item.manifestId(), issues));
        }
        return response;
    }

    /** Links a GitHub issue to a component (owner-only, WIP-only). */
    @PostMapping("/issues")
    public List<GitHubIssueLinkService.LinkedIssue> linkIssue(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestBody LinkIssueRequest request) {
        ScoreUser requester = sessionService.asScoreUser(user);
        CcType type = ccType(request.ccType());
        ManifestId mid = manifestId(type, request.manifestId());
        issueLinkService.link(requester, type, mid,
                request.repoOwner(), request.repoName(), request.issueNumber());
        return issueLinkService.refreshFor(requester, type, mid);
    }

    /** Removes a GitHub issue link (owner-only, WIP-only). */
    @DeleteMapping("/issues/{linkId:[\\d]+}")
    public void unlinkIssue(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("linkId") BigInteger linkId,
            @RequestParam(name = "ccType") String ccType) {
        ScoreUser requester = sessionService.asScoreUser(user);
        issueLinkService.unlink(requester, ccType(ccType), linkId);
    }

    /**
     * Inbound GitHub webhook (permitAll; protected by HMAC-SHA256 of the raw body against the configured
     * webhook secret). Verifies the signature, then hands the event to {@link GitHubWebhookEventDispatcher}
     * which routes it to the matching handler(s) — {@code issues} events are processed asynchronously via
     * Redis pub/sub. Always acknowledges with 200 (GitHub does not retry failures); processing is
     * best-effort and the view-time refresh is the reconciliation safety net.
     */
    @PostMapping("/webhook")
    public ResponseEntity<Void> webhook(
            @RequestHeader(name = "X-Hub-Signature-256", required = false) String signature,
            @RequestHeader(name = "X-GitHub-Event", required = false) String event,
            @RequestBody(required = false) byte[] body) {
        if (body == null || !service.verifyWebhookSignature(body, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            webhookEventDispatcher.dispatch(event, objectMapper.readTree(body));
        } catch (Exception ignored) {
            // Malformed payload: acknowledge so GitHub does not retry; nothing to process.
        }
        return ResponseEntity.ok().build();
    }
}
