package org.oagi.score.gateway.http.api.oas_management.service;

import org.oagi.score.gateway.http.api.bie_management.service.BieQueryService;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentWordDictionary;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.SpellingCorrectedResult;
import org.oagi.score.gateway.http.common.filter.SpellingCorrectingSearch;
import org.jooq.types.ULong;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.context_management.business_context.service.BusinessContextQueryService;
import org.oagi.score.gateway.http.api.oas_management.controller.payload.*;
import org.oagi.score.gateway.http.api.oas_management.model.*;
import org.oagi.score.gateway.http.api.oas_management.repository.BieForOasDocCommandRepository;
import org.oagi.score.gateway.http.api.oas_management.repository.BieForOasDocQueryRepository;
import org.oagi.score.gateway.http.api.oas_management.repository.OasDocCommandRepository;
import org.oagi.score.gateway.http.api.oas_management.repository.OasDocQueryRepository;
import org.oagi.score.gateway.http.api.oas_management.repository.criteria.*;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.PageResponse;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.util.regex.Pattern;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.oagi.score.gateway.http.common.repository.jooq.entity.tables.OasDoc.OAS_DOC;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.tables.OasSecurityScheme.OAS_SECURITY_SCHEME;
import static org.oagi.score.gateway.http.common.util.ScoreGuidUtils.randomGuid;

@Service
@Transactional(readOnly = true)
public class OpenAPIDocService {

    private static final int OPEN_API_VERSION_MAX_LENGTH = OAS_DOC.OPEN_API_VERSION.getDataType().length();
    private static final int TERMS_OF_SERVICE_MAX_LENGTH = OAS_DOC.TERMS_OF_SERVICE.getDataType().length();
    private static final int VERSION_MAX_LENGTH = OAS_DOC.VERSION.getDataType().length();
    private static final int CONTACT_URL_MAX_LENGTH = OAS_DOC.CONTACT_URL.getDataType().length();
    private static final int LICENSE_NAME_MAX_LENGTH = OAS_DOC.LICENSE_NAME.getDataType().length();
    private static final int LICENSE_URL_MAX_LENGTH = OAS_DOC.LICENSE_URL.getDataType().length();
    // Issue #1729
    private static final int SCHEME_NAME_MAX_LENGTH = OAS_SECURITY_SCHEME.SCHEME_NAME.getDataType().length();
    // Issue #1891: the key of the components.securitySchemes map, per the Components Object of the OpenAPI Specification.
    private static final Pattern SCHEME_NAME_PATTERN = Pattern.compile("[a-zA-Z0-9.\\-_]+");
    // Issue #1891: a scope of an oauth2 or openIdConnect scheme is an OAuth 2.0 scope token: printable ASCII without a space,
    // a double quote and a backslash (RFC 6749 section 3.3).
    private static final Pattern SCOPE_NAME_PATTERN = Pattern.compile("[\\x21\\x23-\\x5B\\x5D-\\x7E]+");
    private static final int API_KEY_NAME_MAX_LENGTH = OAS_SECURITY_SCHEME.API_KEY_NAME.getDataType().length();
    private static final int BEARER_FORMAT_MAX_LENGTH = OAS_SECURITY_SCHEME.BEARER_FORMAT.getDataType().length();
    private static final int OPEN_ID_CONNECT_URL_MAX_LENGTH = OAS_SECURITY_SCHEME.OPEN_ID_CONNECT_URL.getDataType().length();

    private final Logger logger = LoggerFactory.getLogger(getClass());

    @Autowired
    private RepositoryFactory repositoryFactory;

    private final SpellingCorrectingSearch documentSpellingCorrectingSearch = new SpellingCorrectingSearch();
    private final SpellingCorrectingSearch bieSpellingCorrectingSearch = new SpellingCorrectingSearch();

    @Autowired
    private ComponentWordDictionary componentWordDictionary;

    @Autowired
    private BieQueryService bieQueryService;

    private OasDocCommandRepository command(ScoreUser requester) {
        return repositoryFactory.oasDocCommandRepository(requester);
    };

    private OasDocQueryRepository query(ScoreUser requester) {
        return repositoryFactory.oasDocQueryRepository(requester);
    };

    private BieForOasDocCommandRepository bieForOasDocCommand(ScoreUser requester) {
        return repositoryFactory.bieForOasDocCommandRepository(requester);
    }

    private BieForOasDocQueryRepository bieForOasDocQuery(ScoreUser requester) {
        return repositoryFactory.bieForOasDocQueryRepository(requester);
    }

    @Autowired
    private BusinessContextQueryService businessContextQueryService;

    public GetOasDocResponse getOasDoc(ScoreUser requester, GetOasDocRequest request) {
        GetOasDocResponse response = query(requester).getOasDoc(request);
        return response;
    }

    public GetOasDocListResponse getOasDocList(ScoreUser requester, GetOasDocListRequest request) {
        GetOasDocListResponse response = query(requester).getOasDocList(request);
        return response;
    }

    /**
     * Like {@link #getOasDocList}, but when the title search finds nothing, the list is searched again with its
     * spelling corrected, see {@link SpellingCorrectingSearch}.
     */
    public SpellingCorrectedResult<OasDoc> getOasDocListCorrectingSpelling(
            ScoreUser requester, GetOasDocListRequest request) {

        return documentSpellingCorrectingSearch.search(
                oasDocsOf(requester, request), request.getTitle(),
                term -> {
                    request.setTitle(term);
                    return oasDocsOf(requester, request);
                },
                () -> query(requester).getDistinctOasDocTitleList(),
                () -> componentWordDictionary.get(requester));
    }

    private ResultAndCount<OasDoc> oasDocsOf(ScoreUser requester, GetOasDocListRequest request) {
        GetOasDocListResponse response = getOasDocList(requester, request);
        return new ResultAndCount<>(response.getResults(), response.getLength());
    }

    @Transactional
    public CreateOasDocResponse createOasDoc(ScoreUser requester, CreateOasDocRequest request) {
        validateOasDocTitle(request.getTitle());
        validateOasDocRequest(
                request.getOpenAPIVersion(),
                request.getTermsOfService(),
                request.getVersion(),
                request.getContactUrl(),
                request.getLicenseName(),
                request.getLicenseUrl());
        validateSecuritySchemes(request.getSecuritySchemes());
        validateSecurityRequirements(request.getSecuritySchemes(), request.getSecurityRequirements());
        OasDocHttpHeaderPolicy.validate(request.getHttpHeaders(), request.getOpenAPIVersion());
        // Enforce document uniqueness server-side (the frontend's check_uniqueness is advisory only).
        assertOasDocUnique(requester, null,
                request.getTitle(), request.getOpenAPIVersion(), request.getVersion());
        CreateOasDocResponse response = command(requester).createOasDoc(request);
        return response;
    }

    @Transactional
    public UpdateOasDocResponse updateOasDoc(ScoreUser requester, UpdateOasDocRequest request) {
        validateOasDocTitle(request.getTitle());
        validateOasDocRequest(
                request.getOpenAPIVersion(),
                request.getTermsOfService(),
                request.getVersion(),
                request.getContactUrl(),
                request.getLicenseName(),
                request.getLicenseUrl());
        validateSecuritySchemes(request.getSecuritySchemes());
        validateSecurityRequirements(request.getSecuritySchemes(), request.getSecurityRequirements());
        OasDocHttpHeaderPolicy.validate(request.getHttpHeaders(), request.getOpenAPIVersion());
        // Enforce document uniqueness server-side, excluding this document's own id (the frontend's
        // check_uniqueness is advisory only).
        assertOasDocUnique(requester,
                (request.getOasDocId() != null) ? request.getOasDocId().value() : null,
                request.getTitle(), request.getOpenAPIVersion(), request.getVersion());
        UpdateOasDocResponse response = command(requester).updateOasDoc(request);
        return response;
    }

    @Transactional
    public DeleteOasDocResponse deleteOasDoc(ScoreUser requester, DeleteOasDocRequest request) {
        DeleteOasDocResponse response = command(requester).deleteOasDoc(request);
        return response;
    }

    public GetBieForOasDocResponse getBieForOasDoc(ScoreUser requester, GetBieForOasDocRequest request) {
        GetBieForOasDocResponse response = bieForOasDocQuery(requester).getBieForOasDoc(request);
        return response;
    }

    // The document's distinct BIE releases, resolved in a single DB query. Feeds the Error Response
    // "apply to all" ConfirmMessage Branch selector (replaces fetching the whole paginated BIE list).
    public List<OasDocReleaseSummary> getDistinctReleasesForOasDoc(ScoreUser requester, OasDocId oasDocId) {
        return bieForOasDocQuery(requester).getDistinctReleases(oasDocId);
    }

    public PageResponse<BieForOasDoc> selectBieForOasDoc(ScoreUser requester, BieForOasDocListRequest request) {
        PageRequest pageRequest = request.getPageRequest();
        PageResponse<BieForOasDoc> result = new SelectBieForOasDocListArguments(
                repositoryFactory.oasDocQueryRepository(requester))
                .setOasDocId(request.getOasDocId())
                .setDen(request.getDen())
                .setPropertyTerm(request.getPropertyTerm())
                .setBusinessContext(request.getBusinessContext())
                .setVersion(request.getVersion())
                .setRemark(request.getRemark())
                .setAsccpManifestId(request.getAsccpManifestId())
                .setExcludePropertyTerms(request.getExcludePropertyTerms())
                .setExcludeTopLevelAsbiepIds(request.getExcludeTopLevelAsbiepIds())
                .setStates(request.getStates())
                .setLibraryId(request.getLibraryId())
                .setReleaseId(request.getReleaseId())
                .setOwnerLoginIdList(request.getOwnerLoginIdList())
                .setUpdaterLoginIdList(request.getUpdaterLoginIdList())
                .setUpdateDate(request.getUpdateStartDate(), request.getUpdateEndDate())
                .setAccess(ULong.valueOf(requester.userId().value()), request.getAccess())
                .setOwnedByDeveloper(request.getOwnedByDeveloper())
                .setSort((pageRequest.sorts().isEmpty()) ? null : pageRequest.sorts().get(0).field(),
                        (pageRequest.sorts().isEmpty()) ? null : pageRequest.sorts().get(0).direction().name())
                .setOffset(pageRequest.pageOffset(), pageRequest.pageSize())
                .fetch();

        List<BieForOasDoc> bieForOasDocList = result.getList();
        bieForOasDocList.forEach(bieForOasDoc -> {
            bieForOasDoc.setBusinessContexts(
                    businessContextQueryService.getBusinessContextSummaryList(
                            requester, bieForOasDoc.getTopLevelAsbiepId(), request.getBusinessContext())
            );
        });

        PageResponse<BieForOasDoc> response = new PageResponse();
        response.setList(bieForOasDocList);
        response.setPage(pageRequest.pageIndex());
        response.setSize(pageRequest.pageSize());
        response.setLength(result.getLength());
        return response;
    }

    /**
     * Like {@link #selectBieForOasDoc}, but when the DEN search finds nothing, the BIEs are searched again with its
     * spelling corrected, see {@link SpellingCorrectingSearch}.
     */
    public SpellingCorrectedResult<BieForOasDoc> selectBieForOasDocCorrectingSpelling(
            ScoreUser requester, BieForOasDocListRequest request) {

        return bieSpellingCorrectingSearch.search(
                selectableBiesOf(requester, request), request.getDen(),
                term -> {
                    request.setDen(term);
                    return selectableBiesOf(requester, request);
                },
                () -> bieQueryService.getBieSearchNameList(requester));
    }

    private ResultAndCount<BieForOasDoc> selectableBiesOf(ScoreUser requester, BieForOasDocListRequest request) {
        PageResponse<BieForOasDoc> page = selectBieForOasDoc(requester, request);
        return new ResultAndCount<>(page.getList(), page.getLength());
    }

    @Transactional
    public AddBieForOasDocResponse addBieForOasDoc(ScoreUser requester, AddBieForOasDocRequest request) {
        UserId userId = requester.userId();
        if (userId == null) {
            throw new IllegalArgumentException("`userId` parameter must not be null.");
        }
        if (request.getOasDocId() == null) {
            throw new IllegalArgumentException("`oasDocId` parameter must not be null.");
        }
        if (request.getTopLevelAsbiepId() == null) {
            throw new IllegalArgumentException("`TopLevelAsbiepId` parameter must not be null.");
        }

        long millis = System.currentTimeMillis();

        var command = repositoryFactory.oasDocCommandRepository(requester);

        OasMessageBodyId oasMessageBodyId = new InsertOasMessageBodyArguments(command)
                .setUserId(userId)
                .setTopLevelAsbiepId(request.getTopLevelAsbiepId())
                .setTimestamp(millis)
                .execute();

        // Issue #1492: find-or-create the (oasDocId, path) resource and the (resourceId, verb) operation
        // so a Request BIE and a Response BIE for one endpoint share ONE oas_operation instead of minting
        // two distinct operations on the same (path, verb).
        OperationShell shell = ensureOperationShell(command, userId, millis,
                request.getOasDocId(), request.getPath(), request.getRef(), request.getVerb(),
                request.getOperationId(), request.getSummary(),
                request.getDescriptionForOperation(), request.isDeprecatedForOperation());
        OasOperationId oasOperationId = shell.operationId();

        if (!request.isOperationIdJudgedLater() && !shell.operationExisted() && request.getOperationId() != null && !request.getOperationId().isBlank()) {
            assertOperationIdsAvailable(command, request.getOasDocId(), Map.of(oasOperationId, request.getOperationId()),
                    endpointOf(oasOperationId, request.getPath(), request.getVerb()));
        }

        // Issue #1492: reject a 2nd Request (or 2nd Response) on a (path, verb) that already has one.
        assertOperationHasNoBodyOfType(command, oasOperationId, request.isOasRequest(),
                request.getVerb(), request.getPath());

        // Issue #1492: only tag a NEWLY created operation; do not duplicate tags on an existing op.
        attachTagIfNew(command, userId, shell.operationExisted(), request.getTagName(), oasOperationId);

        // Issue #1791: what the operation was, before the body that may make it a GET that returns an array
        OasOperationParameterState parametersBefore = shell.operationExisted()
                ? command.captureOperationParameters(oasOperationId) : OasOperationParameterState.NONE;

        OasRequestId oasRequestId = null;
        OasResponseId oasResponseId = null;
        if (request.isOasRequest()) {
            oasRequestId = new InsertOasRequestArguments(command)
                    .setUserId(userId)
                    .setOasOperationId(oasOperationId)
                    .setOasMessageBodyId(oasMessageBodyId)
                    .setDescription(request.getDescription())
                    .setMakeArrayIndicator(request.isMakeArrayIndicator())
                    .setSuppressRootIndicator(request.isSuppressRootIndicator())
                    .setIncludePaginationIndicator(request.isIncludePaginationIndicator())
                    .setIncludeMetaHeaderIndicator(request.isIncludeMetaHeaderIndicator())
                    .setRequired(request.isRequiredForRequestBody())
                    .setTimestamp(millis)
                    .execute();
        } else {
            oasResponseId = new InsertOasResponseArguments(command)
                    .setUserId(userId)
                    .setOasOperationId(oasOperationId)
                    .setOasMessageBodyId(oasMessageBodyId)
                    .setDescription(request.getDescription())
                    .setMakeArrayIndicator(request.isMakeArrayIndicator())
                    .setSuppressRootIndicator(request.isSuppressRootIndicator())
                    .setIncludePaginationIndicator(request.isIncludePaginationIndicator())
                    .setIncludeMetaHeaderIndicator(request.isIncludeMetaHeaderIndicator())
                    .setTimestamp(millis)
                    .execute();
        }
        command.reconcileOperationParameters(oasOperationId, parametersBefore, userId);

        // Issue #1347: a NEWLY created operation inherits the document's prevailing error-response body
        // type (all-PROBLEM_DETAILS -> PROBLEM_DETAILS; all-CONFIRM_MESSAGE -> the release-matched
        // ConfirmMessage BIE if unambiguous; otherwise No Response Body). Reusing an existing operation
        // (e.g. adding a Response to an op that already has a Request) keeps its current value untouched.
        applyInheritedErrorResponseIfNew(requester, shell.operationExisted(), request.getOasDocId(), oasOperationId);

        return new AddBieForOasDocResponse(oasRequestId != null ? oasRequestId : null,
                oasResponseId != null ? oasResponseId : null);
    }

    /**
     * Issue #1730: Adds an API operation (endpoint) that does NOT reference a BIE.
     *
     * A BIE-less message body (top_level_asbiep_id = NULL) is created and linked to either an
     * {@code oas_request} (Request-type message body, no schema) or an {@code oas_response}
     * (Response-type, carrying the chosen HTTP status code such as 202/204) without any content
     * schema, so the OpenAPI generator can emit a bodyless operation.
     */
    @Transactional
    public AddBieForOasDocResponse addOperationForOasDoc(ScoreUser requester, AddOperationForOasDocRequest request) {
        UserId userId = requester.userId();
        if (userId == null) {
            throw new IllegalArgumentException("`userId` parameter must not be null.");
        }
        if (request.getOasDocId() == null) {
            throw new IllegalArgumentException("`oasDocId` parameter must not be null.");
        }
        if (request.getVerb() == null) {
            throw new IllegalArgumentException("`verb` parameter must not be null.");
        }
        OasOperationNaming.resourcePathError(request.getPath()).ifPresent(error -> {
            throw new IllegalArgumentException(error);
        });

        long millis = System.currentTimeMillis();

        var command = repositoryFactory.oasDocCommandRepository(requester);

        // Issue #1730: BIE-less endpoint -> empty message body (top_level_asbiep_id = NULL).
        OasMessageBodyId oasMessageBodyId = new InsertOasMessageBodyArguments(command)
                .setUserId(userId)
                .setTopLevelAsbiepId(null)
                .setTimestamp(millis)
                .execute();

        // Issue #1492: find-or-create the (oasDocId, path) resource + (resourceId, verb)
        // operation so a bodyless add attaches to the SAME operation that a sibling body uses.
        OperationShell shell = ensureOperationShell(command, userId, millis,
                request.getOasDocId(), request.getPath(), request.getRef(), request.getVerb(),
                request.getOperationId(), request.getSummary(), request.getDescription(), false);
        OasOperationId oasOperationId = shell.operationId();

        if (!request.isOperationIdJudgedLater() && !shell.operationExisted() && request.getOperationId() != null && !request.getOperationId().isBlank()) {
            assertOperationIdsAvailable(command, request.getOasDocId(), Map.of(oasOperationId, request.getOperationId()),
                    endpointOf(oasOperationId, request.getPath(), request.getVerb()));
        }

        // Issue #1492: reject a 2nd Request (or 2nd Response) on a (path, verb) that already has one.
        assertOperationHasNoBodyOfType(command, oasOperationId, request.isOasRequest(),
                request.getVerb(), request.getPath());

        // Issue #1492: only tag a NEWLY created operation; do not duplicate tags on an existing op.
        attachTagIfNew(command, userId, shell.operationExisted(), request.getTagName(), oasOperationId);

        // Issue #1791: what the operation was, before the body that may make it a GET that returns an array
        OasOperationParameterState parametersBefore = shell.operationExisted()
                ? command.captureOperationParameters(oasOperationId) : OasOperationParameterState.NONE;

        OasRequestId oasRequestId = null;
        OasResponseId oasResponseId = null;
        if (request.isOasRequest()) {
            // Request-type message body: no BIE schema and no status code; the generator omits
            // (empties) the requestBody.
            oasRequestId = new InsertOasRequestArguments(command)
                    .setUserId(userId)
                    .setOasOperationId(oasOperationId)
                    .setOasMessageBodyId(oasMessageBodyId)
                    .setDescription(request.getDescription())
                    .setMakeArrayIndicator(false)
                    // Issue #1730: Suppress Root defaults to checked for added (BIE-less) operations.
                    .setSuppressRootIndicator(true)
                    .setIncludePaginationIndicator(false)
                    .setIncludeMetaHeaderIndicator(false)
                    .setRequired(false)
                    .setTimestamp(millis)
                    .execute();
        } else {
            // Response-type message body: carries the HTTP status code (e.g. 202/204), no content schema.
            String httpStatusCode = (request.getHttpStatusCode() != null)
                    ? String.valueOf(request.getHttpStatusCode()) : null;
            oasResponseId = new InsertOasResponseArguments(command)
                    .setUserId(userId)
                    .setOasOperationId(oasOperationId)
                    .setOasMessageBodyId(oasMessageBodyId)
                    .setDescription(request.getDescription())
                    .setHttpStatusCode(httpStatusCode)
                    .setMakeArrayIndicator(false)
                    // Issue #1730: Suppress Root defaults to checked for added (BIE-less) operations.
                    .setSuppressRootIndicator(true)
                    .setIncludePaginationIndicator(false)
                    .setIncludeMetaHeaderIndicator(false)
                    .setTimestamp(millis)
                    .execute();
        }

        command.reconcileOperationParameters(oasOperationId, parametersBefore, userId);

        // Issue #1347: a NEWLY created (bodyless) operation inherits the document's prevailing
        // error-response body type. A bodyless operation has no release, so it can only inherit
        // PROBLEM_DETAILS, or a single unambiguous ConfirmMessage BIE used across the document.
        applyInheritedErrorResponseIfNew(requester, shell.operationExisted(), request.getOasDocId(), oasOperationId);

        return new AddBieForOasDocResponse(oasRequestId, oasResponseId);
    }

    /**
     * Issue #1492: an operation can own at most one Request and one Response body.
     * Throws an {@link IllegalArgumentException} (mapped to HTTP 400) when the operation already has a
     * body of the requested type, with the message contracted in the plan (§3.1).
     */
    private void assertOperationHasNoBodyOfType(org.oagi.score.gateway.http.api.oas_management.repository.OasDocCommandRepository command,
                                                OasOperationId oasOperationId, boolean isRequest,
                                                String verb, String path) {
        if (command.operationHasBody(oasOperationId, isRequest)) {
            String bodyType = isRequest ? "Request" : "Response";
            String verbLabel = (verb == null) ? "" : verb.toUpperCase();
            throw new IllegalArgumentException(
                    "This operation (" + verbLabel + " " + path + ") already has a " + bodyType
                            + " body. An operation can have at most one Request and one Response body.");
        }
    }

    private static Map<OasOperationId, Endpoint> endpointOf(OasOperationId oasOperationId, String path, String verb) {
        Endpoint endpoint = Endpoint.of(path, verb);
        return (endpoint == null) ? Map.of() : Map.of(oasOperationId, endpoint);
    }

    /** The path and verb each submitted operation ends up with, where the rows say it. */
    private static Map<OasOperationId, Endpoint> submittedEndpoints(UpdateBieForOasDocRequest request) {
        Map<OasOperationId, Endpoint> endpoints = new LinkedHashMap<>();
        if (request.getBieForOasDocList() != null) {
            for (BieForOasDoc row : request.getBieForOasDocList()) {
                Endpoint endpoint = (row == null || row.getOasOperationId() == null)
                        ? null : Endpoint.of(row.getResourceName(), row.getVerb());
                if (endpoint != null) {
                    endpoints.putIfAbsent(row.getOasOperationId(), endpoint);
                }
            }
        }
        return endpoints;
    }

    /**
     * The operationId each submitted operation ends up with. An operation appears as up to two rows
     * (Request and Response) that carry the same operationId.
     */
    private static Map<OasOperationId, String> submittedOperationIds(UpdateBieForOasDocRequest request) {
        Map<OasOperationId, String> operationIds = new LinkedHashMap<>();
        if (request.getBieForOasDocList() != null) {
            for (BieForOasDoc row : request.getBieForOasDocList()) {
                if (row != null && row.getOasOperationId() != null
                        && row.getOperationId() != null && !row.getOperationId().isBlank()) {
                    operationIds.putIfAbsent(row.getOasOperationId(), row.getOperationId());
                }
            }
        }
        return operationIds;
    }

    /** An OpenAPI operation: a verb on a path. {@code null} when the row does not say which. */
    private record Endpoint(String path, String verb) {
        static Endpoint of(String path, String verb) {
            return (path == null || path.isBlank() || verb == null || verb.isBlank())
                    ? null : new Endpoint(path.trim(), verb.trim().toUpperCase());
        }
    }

    /**
     * The operationId must be unique among the operations of a document, and it is case-sensitive
     * (OpenAPI specification). An operation of the specification is a verb on a path, to which the Request
     * BIE gives the requestBody and the Response BIE the responses; those two can be stored as separate
     * rows, so rows on the same path and verb are one operation and share their operationId.
     * {@code operationIds} maps each row being added or changed to the operationId it will have and
     * {@code endpoints} to its path and verb; an operationId must not span two endpoints, nor be the
     * operationId of an operation on another endpoint that is left as it is. Throws an
     * {@link IllegalArgumentException} (mapped to HTTP 400) otherwise.
     */
    private void assertOperationIdsAvailable(OasDocCommandRepository command, OasDocId oasDocId,
                                             Map<OasOperationId, String> operationIds,
                                             Map<OasOperationId, Endpoint> endpoints) {
        List<OasDocViolation> violations = operationIdViolations(command, oasDocId, operationIds, endpoints);
        if (!violations.isEmpty()) {
            throw new OasDocViolationException(violations);
        }
    }

    /** Every operationId that is used twice among the rows or by an operation of another endpoint that is left as it is. */
    private List<OasDocViolation> operationIdViolations(OasDocCommandRepository command, OasDocId oasDocId,
                                                        Map<OasOperationId, String> operationIds,
                                                        Map<OasOperationId, Endpoint> endpoints) {
        Map<String, Object> endpointOfOperationId = new HashMap<>();
        Set<String> seen = new LinkedHashSet<>();
        Set<String> used = new LinkedHashSet<>();
        for (Map.Entry<OasOperationId, String> entry : operationIds.entrySet()) {
            Endpoint endpoint = endpoints.get(entry.getKey());
            Object identity = (endpoint != null) ? endpoint : entry.getKey();
            Object previous = endpointOfOperationId.putIfAbsent(entry.getValue(), identity);
            if (previous != null && !previous.equals(identity)) {
                used.add(entry.getValue());
            }
            seen.add(entry.getValue());
        }
        Set<OasOperationId> excluded = new HashSet<>(operationIds.keySet());
        for (Endpoint endpoint : new HashSet<>(endpoints.values())) {
            if (endpoint != null) {
                excluded.addAll(command.findOasOperationIdsAtEndpoint(oasDocId, endpoint.path(), endpoint.verb()));
            }
        }
        used.addAll(command.findOperationIdsInOasDoc(oasDocId, seen, excluded));
        List<OasDocViolation> violations = new ArrayList<>();
        for (String operationId : used) {
            violations.addAll(operationIdInUse(operationId, targetsOf(operationIds, operationId)).violations());
        }
        return violations;
    }

    /** The operations being added or changed that have the operationId. */
    private static List<OasOperationId> targetsOf(Map<OasOperationId, String> operationIds, String operationId) {
        return operationIds.entrySet().stream().filter(e -> operationId.equals(e.getValue())).map(Map.Entry::getKey).toList();
    }

    /** The violation says which operations have the operationId, so that the client shows it there. */
    private static OasDocViolationException operationIdInUse(String operationId, List<OasOperationId> targets) {
        String message = "Operation ID must be unique within the document.";
        if (targets.isEmpty()) {
            return new OasDocViolationException(OasDocViolation.of(OasDocViolation.Scope.OPERATION, message));
        }
        return new OasDocViolationException(targets.stream()
                .map(target -> OasDocViolation.ofOperation(target.value(), "operationId", message)).toList());
    }

    /**
     * An operation (a verb on a path) has at most one Request body and one Response body. The rows being changed are
     * checked against each other where they are saved; this is the check against the operations of the document that
     * are left as they are, which may be on another page of the client.
     */
    private List<OasDocViolation> bodySlotViolations(OasDocCommandRepository command, OasDocId oasDocId, UpdateBieForOasDocRequest request) {
        List<OasDocViolation> violations = new ArrayList<>();
        if (request.getBieForOasDocList() == null) {
            return violations;
        }
        Set<OasOperationId> submitted = new HashSet<>(submittedOperationIds(request).keySet());
        Set<String> seen = new HashSet<>();
        for (BieForOasDoc row : request.getBieForOasDocList()) {
            Endpoint endpoint = (row == null) ? null : Endpoint.of(row.getResourceName(), row.getVerb());
            boolean isRequest = row != null && "Request".equals(row.getMessageBody());
            if (endpoint == null || !(isRequest || "Response".equals(row.getMessageBody()))) {
                continue;
            }
            boolean takenByRowsOfTheRequest = !seen.add(endpoint.path() + "|" + endpoint.verb() + "|" + row.getMessageBody());
            Set<OasOperationId> others = new HashSet<>(command.findOperationsWithBodyAtEndpoint(
                    oasDocId, endpoint.path(), endpoint.verb(), isRequest));
            others.removeAll(submitted);
            if (takenByRowsOfTheRequest || !others.isEmpty()) {
                violations.add(new OasDocViolation(OasDocViolation.Scope.OPERATION,
                        row.getOasOperationId() == null ? null : row.getOasOperationId().value(), row.getMessageBody(),
                        "messageBody", "This endpoint already has a " + row.getMessageBody() + " body."));
            }
        }
        return violations;
    }

    /**
     * A verb or a Resource Name that is changed must not make an operation share its path and verb with another one: the
     * document would hold two operations for one endpoint, each with its own Operation ID, Tag, Error Response and
     * Security, of which only one can take effect. (Adding a Request or a Response to an endpoint shares its operation.)
     * An endpoint that already has several operations, as an older or an imported document may, can still be saved: only
     * an operation whose path or verb is changed here is refused, and only for the endpoint it moves to. An operation is
     * refused once, for both of its rows (the violation has no Message Body).
     *
     * @param stored the operations of the document as they are saved
     * @param rows   the rows being saved
     */
    static List<OasDocViolation> newSplitViolations(List<OasOperationEndpoint> stored, List<BieForOasDoc> rows) {
        List<OasDocViolation> violations = new ArrayList<>();
        if (stored == null || stored.isEmpty() || rows == null || rows.isEmpty()) {
            return violations;
        }
        Map<OasOperationId, Endpoint> before = new LinkedHashMap<>();
        for (OasOperationEndpoint operation : stored) {
            Endpoint endpoint = Endpoint.of(operation.path(), operation.verb());
            if (operation.oasOperationId() != null && endpoint != null) {
                before.put(new OasOperationId(operation.oasOperationId()), endpoint);
            }
        }
        // the Request row and the Response row of an operation may say different ones when only one was edited: the edit is the
        // one that differs from what is saved
        Map<OasOperationId, Endpoint> after = new LinkedHashMap<>(before);
        for (BieForOasDoc row : rows) {
            Endpoint endpoint = (row == null || row.getOasOperationId() == null)
                    ? null : Endpoint.of(row.getResourceName(), row.getVerb());
            if (endpoint != null && before.containsKey(row.getOasOperationId())
                    && !endpoint.equals(before.get(row.getOasOperationId()))) {
                after.put(row.getOasOperationId(), endpoint);
            }
        }
        Map<Endpoint, Long> operationsAt = after.values().stream()
                .collect(java.util.stream.Collectors.groupingBy(e -> e, java.util.stream.Collectors.counting()));
        Set<OasOperationId> reported = new HashSet<>();
        for (BieForOasDoc row : rows) {
            if (row == null || row.getOasOperationId() == null || !before.containsKey(row.getOasOperationId())) {
                continue;
            }
            Endpoint moved = after.get(row.getOasOperationId());
            Endpoint from = before.get(row.getOasOperationId());
            if (moved.equals(from) || operationsAt.get(moved) < 2 || !reported.add(row.getOasOperationId())) {
                continue;
            }
            String field = moved.verb().equals(from.verb()) ? "resourceName" : "verb";
            violations.add(new OasDocViolation(OasDocViolation.Scope.OPERATION, row.getOasOperationId().value(),
                    null, field, "This Resource Name already has a " + moved.verb()
                    + " operation. An endpoint has one operation, with one Operation ID, Tag, Error Response and Security: "
                    + "delete or move the other one first."));
        }
        return violations;
    }

    /**
     * The (resource, verb) operation an add attaches to, plus whether that operation already existed.
     * Shared by {@link #addBieForOasDoc} (BIE-backed body) and {@link #addOperationForOasDoc}
     * (bodyless #1730), since both find-or-create the same (oasDocId, path) resource and
     * (resourceId, verb) operation before persisting their body.
     */
    private record OperationShell(OasOperationId operationId, boolean operationExisted) {
    }

    /**
     * Issue #1492: find-or-create the (oasDocId, path) resource and the (resourceId, verb) operation so a
     * Request and a Response for one endpoint share ONE oas_operation. The operation-level fields
     * (summary/description/deprecated) differ between the BIE-backed and bodyless add paths, so they are
     * passed in; {@code operationExisted} is captured BEFORE the find-or-create so callers can gate the
     * NEW-operation-only steps (tagging, inherited error response).
     */
    private OperationShell ensureOperationShell(OasDocCommandRepository command, UserId userId, long millis,
                                                OasDocId oasDocId, String path, String ref, String verb,
                                                String operationId, String summary, String description,
                                                boolean deprecated) {
        OasResourceId oasResourceId = command.findOrCreateOasResource(new InsertOasResourceArguments(command)
                .setUserId(userId)
                .setOasDocId(oasDocId)
                .setPath(path)
                .setRef(ref)
                .setTimestamp(millis));

        boolean operationExisted = command.findOasOperationId(oasResourceId, verb) != null;
        OasOperationId oasOperationId = command.findOrCreateOasOperation(new InsertOasOperationArguments(command)
                .setUserId(userId)
                .setOperationId(operationId)
                .setOasResourceId(oasResourceId)
                .setVerb(verb)
                .setSummary(summary)
                .setDescription(description)
                .setDeprecated(deprecated)
                .setTimestamp(millis));
        return new OperationShell(oasOperationId, operationExisted);
    }

    /**
     * Issue #1492: attach a tag to a NEWLY created operation only — reusing an existing operation must not
     * duplicate its tag. No-op when the operation already existed or the tag name is blank.
     */
    private void attachTagIfNew(OasDocCommandRepository command, UserId userId, boolean operationExisted,
                                String tagName, OasOperationId oasOperationId) {
        if (!operationExisted && tagName != null && !tagName.isBlank()) {
            OasTagId oasTagId = new InsertOasTagArguments(command)
                    .setUserId(userId)
                    .setGuid(randomGuid())
                    .setName(tagName)
                    .execute();
            new InsertOasResourceTagArguments(command)
                    .setUserId(userId)
                    .setOasOperationId(oasOperationId)
                    .setOasTagId(oasTagId)
                    .execute();
        }
    }

    /**
     * Issue #1347: apply the document's inherited error-response body type to a NEWLY created operation
     * only. Reusing an existing operation keeps its current value untouched.
     */
    private void applyInheritedErrorResponseIfNew(ScoreUser requester, boolean operationExisted,
                                                  OasDocId oasDocId, OasOperationId oasOperationId) {
        if (!operationExisted) {
            applyInheritedErrorResponse(requester, oasDocId, oasOperationId);
        }
    }

    private void validateOasDocTitle(String title) {
        if (isBlank(title)) {
            throw new IllegalArgumentException("`title` must not be blank.");
        }
    }

    private void validateOasDocRequest(String openApiVersion,
                                       String termsOfService,
                                       String version,
                                       String contactUrl,
                                       String licenseName,
                                       String licenseUrl) {
        validateMaxLength("openAPIVersion", openApiVersion, OPEN_API_VERSION_MAX_LENGTH);
        validateMaxLength("termsOfService", termsOfService, TERMS_OF_SERVICE_MAX_LENGTH);
        validateMaxLength("version", version, VERSION_MAX_LENGTH);
        validateMaxLength("contactUrl", contactUrl, CONTACT_URL_MAX_LENGTH);
        validateMaxLength("licenseName", licenseName, LICENSE_NAME_MAX_LENGTH);
        validateMaxLength("licenseUrl", licenseUrl, LICENSE_URL_MAX_LENGTH);
    }

    /**
     * Issue #1729: validate the list of OpenAPI 3.0.3 Security Schemes. An empty/null list keeps the
     * legacy default OAuth2 scheme. Each scheme needs a unique, non-blank Scheme Name (the
     * components.securitySchemes map key) and valid type-specific fields.
     */
    private void validateSecuritySchemes(List<OasSecurityScheme> schemes) {
        if (schemes == null || schemes.isEmpty()) {
            return;
        }
        Set<String> explicitNames = new HashSet<>();
        for (OasSecurityScheme scheme : schemes) {
            if (scheme == null) {
                continue;
            }
            String name = scheme.getSchemeName();
            // Scheme Name is optional; a blank falls back to a unique type-derived default at persist time.
            if (!isBlank(name)) {
                validateMaxLength("schemeName", name, SCHEME_NAME_MAX_LENGTH);
                if (!SCHEME_NAME_PATTERN.matcher(name.trim()).matches()) {
                    throw new IllegalArgumentException("Invalid security scheme name: '" + name.trim()
                            + "'. A name has only letters, digits, '.', '-' and '_'.");
                }
                if (!explicitNames.add(name.trim())) {
                    throw new IllegalArgumentException("Duplicate security scheme name: " + name.trim());
                }
            }
            validateSecurityScheme(scheme);
        }
    }

    /**
     * Validate a single Security Scheme's type-specific fields per OpenAPI 3.0.3:
     * <ul>
     *   <li>apiKey -&gt; {@code in} (query|header|cookie) and {@code name} are required</li>
     *   <li>http -&gt; {@code scheme} (bearer|basic) is required; bearer also requires
     *       {@code bearerFormat}; basic suppresses {@code bearerFormat}</li>
     *   <li>oauth2 -&gt; no extra required fields (uses the example.com authorizationCode flow)</li>
     *   <li>openIdConnect -&gt; {@code openIdConnectUrl} is required</li>
     * </ul>
     */
    private void validateSecurityScheme(OasSecurityScheme scheme) {
        String type = scheme.getType();
        if (isBlank(type)) {
            throw new IllegalArgumentException("Security scheme `type` is required.");
        }
        switch (type) {
            case "oauth2":
                validateOAuthFlows(scheme.getFlows());
                break;
            case "apiKey":
                if (isBlank(scheme.getApiKeyIn())) {
                    throw new IllegalArgumentException("`in` is required for an apiKey security scheme.");
                }
                if (!List.of("query", "header", "cookie").contains(scheme.getApiKeyIn())) {
                    throw new IllegalArgumentException("`in` must be one of query, header, cookie.");
                }
                if (isBlank(scheme.getApiKeyName())) {
                    throw new IllegalArgumentException("`name` is required for an apiKey security scheme.");
                }
                validateMaxLength("name", scheme.getApiKeyName(), API_KEY_NAME_MAX_LENGTH);
                break;
            case "http":
                if (isBlank(scheme.getHttpScheme())) {
                    throw new IllegalArgumentException("`scheme` is required for an http security scheme.");
                }
                if ("bearer".equalsIgnoreCase(scheme.getHttpScheme())) {
                    // bearerFormat is an optional hint for the bearer scheme.
                    if (!isBlank(scheme.getBearerFormat())) {
                        validateMaxLength("bearerFormat", scheme.getBearerFormat(), BEARER_FORMAT_MAX_LENGTH);
                    }
                } else if ("basic".equalsIgnoreCase(scheme.getHttpScheme())) {
                    // bearerFormat is not applicable to the basic scheme.
                    scheme.setBearerFormat(null);
                } else {
                    throw new IllegalArgumentException("`scheme` must be one of bearer, basic.");
                }
                break;
            case "openIdConnect":
                if (isBlank(scheme.getOpenIdConnectUrl())) {
                    throw new IllegalArgumentException("`openIdConnectUrl` is required for an openIdConnect security scheme.");
                }
                validateMaxLength("openIdConnectUrl", scheme.getOpenIdConnectUrl(), OPEN_ID_CONNECT_URL_MAX_LENGTH);
                break;
            default:
                throw new IllegalArgumentException("Unsupported security scheme type: " + type);
        }
    }

    private static final List<String> OAUTH_FLOW_TYPES =
            List.of("implicit", "password", "clientCredentials", "authorizationCode", "deviceAuthorization");

    /**
     * Issue #1729: validate an oauth2 scheme's OAuth Flows Object. At least one flow is REQUIRED (the
     * generator no longer fabricates a default, so a flowless oauth2 scheme would emit a useless
     * `flows: {}`). Each flow needs a valid, unique type and the URLs that its type requires per
     * OpenAPI 3.0.3 (deviceAuthorization is 3.2 and is gated out of the generated output).
     */
    private void validateScopeName(String scopeName) {
        if (!isBlank(scopeName) && !SCOPE_NAME_PATTERN.matcher(scopeName.trim()).matches()) {
            throw new IllegalArgumentException("Invalid scope name: '" + scopeName.trim()
                    + "'. A scope has only ASCII letters, digits and symbols, without a space, a double quote or a backslash.");
        }
    }

    private void validateOAuthFlows(List<OasOAuthFlow> flows) {
        if (flows == null || flows.isEmpty()) {
            throw new IllegalArgumentException("An oauth2 security scheme requires at least one OAuth flow.");
        }
        Set<String> flowTypes = new HashSet<>();
        for (OasOAuthFlow flow : flows) {
            if (flow == null) {
                continue;
            }
            String ft = flow.getFlowType();
            if (isBlank(ft) || !OAUTH_FLOW_TYPES.contains(ft)) {
                throw new IllegalArgumentException("Invalid OAuth flow type: " + ft);
            }
            if (!flowTypes.add(ft)) {
                throw new IllegalArgumentException("Duplicate OAuth flow type: " + ft);
            }
            boolean needsAuthUrl = "implicit".equals(ft) || "authorizationCode".equals(ft);
            boolean needsTokenUrl = "password".equals(ft) || "clientCredentials".equals(ft)
                    || "authorizationCode".equals(ft) || "deviceAuthorization".equals(ft);
            if (needsAuthUrl && isBlank(flow.getAuthorizationUrl())) {
                throw new IllegalArgumentException("`authorizationUrl` is required for the " + ft + " flow.");
            }
            if (needsTokenUrl && isBlank(flow.getTokenUrl())) {
                throw new IllegalArgumentException("`tokenUrl` is required for the " + ft + " flow.");
            }
            if ("deviceAuthorization".equals(ft) && isBlank(flow.getDeviceAuthorizationUrl())) {
                throw new IllegalArgumentException("`deviceAuthorizationUrl` is required for the deviceAuthorization flow.");
            }
            if (flow.getScopes() != null) {
                for (OasOAuthScope scope : flow.getScopes()) {
                    if (scope != null) {
                        validateScopeName(scope.getScopeName());
                    }
                }
            }
        }
    }

    private void validateSecurityRequirements(List<OasSecurityScheme> schemes,
                                              List<OasSecurityRequirement> requirements) {
        if (requirements == null || requirements.isEmpty()) {
            return;
        }
        // Key by the SAME resolved name the persistence/generator emit (trimmed schemeName, else a
        // type-derived default) so a requirement that references a derived name is not falsely rejected.
        Map<String, OasSecurityScheme> schemeMap = (schemes == null ? List.<OasSecurityScheme>of() : schemes).stream()
                .filter(scheme -> scheme != null && !isBlank(scheme.getType()))
                .collect(Collectors.toMap(this::resolvedSchemeName, scheme -> scheme, (a, b) -> a));
        for (OasSecurityRequirement requirement : requirements) {
            if (requirement == null || requirement.isAnonymous()) {
                continue;
            }
            if (requirement.getSchemes() == null || requirement.getSchemes().isEmpty()) {
                continue;
            }
            for (OasSecurityRequirementScheme requirementScheme : requirement.getSchemes()) {
                if (requirementScheme == null || isBlank(requirementScheme.getSchemeName())) {
                    continue;
                }
                OasSecurityScheme scheme = schemeMap.get(requirementScheme.getSchemeName().trim());
                if (scheme == null) {
                    throw new IllegalArgumentException("Unknown security scheme: " + requirementScheme.getSchemeName());
                }
                if (!"oauth2".equals(scheme.getType()) && !"openIdConnect".equals(scheme.getType())
                        && requirementScheme.getScopes() != null && !requirementScheme.getScopes().isEmpty()) {
                    throw new IllegalArgumentException("Scopes are only allowed for oauth2 or openIdConnect security schemes.");
                }
                if ("openIdConnect".equals(scheme.getType()) && requirementScheme.getScopes() != null) {
                    requirementScheme.getScopes().forEach(this::validateScopeName);
                }
                if ("oauth2".equals(scheme.getType())) {
                    Set<String> declaredScopes = collectOAuthScopeNames(scheme);
                    if (requirementScheme.getScopes() != null) {
                        for (String scope : requirementScheme.getScopes()) {
                            validateScopeName(scope);
                            if (!isBlank(scope) && !declaredScopes.contains(scope.trim())) {
                                throw new IllegalArgumentException("Unknown OAuth2 scope: " + scope);
                            }
                        }
                    }
                }
            }
        }
    }

    // Mirror resolveSchemeNameFor (generator) / typeDefaultName (persistence): the components.securitySchemes
    // key is the trimmed schemeName when present, otherwise a type-derived default.
    private String resolvedSchemeName(OasSecurityScheme scheme) {
        if (!isBlank(scheme.getSchemeName())) {
            return scheme.getSchemeName().trim();
        }
        String type = scheme.getType();
        if ("apiKey".equalsIgnoreCase(type)) {
            return "ApiKeyAuth";
        }
        if ("http".equalsIgnoreCase(type)) {
            return "basic".equalsIgnoreCase(scheme.getHttpScheme()) ? "BasicAuth" : "BearerAuth";
        }
        if ("openIdConnect".equalsIgnoreCase(type)) {
            return "OpenID";
        }
        return "OAuth2";
    }

    private Set<String> collectOAuthScopeNames(OasSecurityScheme scheme) {
        Set<String> scopeNames = new HashSet<>();
        if (scheme.getFlows() == null) {
            return scopeNames;
        }
        for (OasOAuthFlow flow : scheme.getFlows()) {
            if (flow == null || flow.getScopes() == null) {
                continue;
            }
            for (OasOAuthScope scope : flow.getScopes()) {
                if (scope != null && !isBlank(scope.getScopeName())) {
                    scopeNames.add(scope.getScopeName().trim());
                }
            }
        }
        return scopeNames;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void validateMaxLength(String fieldName, String value, int maxLength) {
        if (value != null && value.length() > maxLength) {
            throw new IllegalArgumentException(
                    String.format("`%s` must not exceed %d characters.", fieldName, maxLength));
        }
    }

    // Server-side guard mirroring the frontend `check_uniqueness`: an OpenAPI document is unique on
    // (Title, OpenAPI Version, Document Version). `oasDocId` is null on create (no
    // self-exclusion) and the current id on update (so a document does not conflict with itself).
    private void assertOasDocUnique(ScoreUser requester, BigInteger oasDocId,
                                    String title, String openAPIVersion, String version) {
        // The uniqueness query requires title + OpenAPI version; if either is absent, leave it to the
        // field-level validation / persistence to surface the problem rather than throwing a vague error.
        if (isBlank(title) || isBlank(openAPIVersion)) {
            return;
        }
        OasDoc probe = new OasDoc();
        probe.setOasDocId(oasDocId);
        probe.setTitle(title);
        probe.setOpenAPIVersion(openAPIVersion);
        probe.setVersion(version);
        // checkOasDocUniqueness returns true when unique (no conflicting row).
        if (!checkOasDocUniqueness(requester, probe)) {
            throw new IllegalArgumentException(
                    "An OpenAPI document with the same Title, OpenAPI Version, and Document Version already exists.");
        }
    }

    @Transactional
    public DeleteBieForOasDocResponse deleteBieForOasDoc(ScoreUser requester, DeleteBieForOasDocRequest request) {
        DeleteBieForOasDocResponse response =
                bieForOasDocCommand(requester).deleteBieForOasDoc(request);
        return response;

    }

    public boolean checkOasDocUniqueness(ScoreUser requester, OasDoc oasDoc) {
        var query = repositoryFactory.oasDocQueryRepository(requester);
        return query.checkOasDocUniqueness(oasDoc);
    }

    public boolean checkOasDocTitleUniqueness(ScoreUser requester, OasDoc oasDoc) {
        var query = repositoryFactory.oasDocQueryRepository(requester);
        return query.checkOasDocTitleUniqueness(oasDoc);
    }

    @Transactional
    public UpdateBieForOasDocResponse updateDetails(ScoreUser requester, UpdateBieForOasDocRequest request) {
        // Every rule that the rows break is said at once, each with the row it is about.
        List<OasDocViolation> violations = new ArrayList<>();

        // The Request row and the Response row of an operation say its Tag, verb and Operation ID once each: they are
        // made to agree before the rows are checked and saved, or the row that is saved last would write back what the
        // other one edited.
        if (request.getBieForOasDocList() != null) {
            Set<OasOperationId> operationsWithSeveralRows =
                    OasOperationRowAgreement.operationsWithSeveralRows(request.getBieForOasDocList());
            if (!operationsWithSeveralRows.isEmpty()) {
                violations.addAll(OasOperationRowAgreement.reconcile(request.getBieForOasDocList(),
                        command(requester).findOperationProperties(request.getOasDocId(), operationsWithSeveralRows)));
            }
        }

        // Issue #1729: per-operation security overrides are persisted through this path (not the OasDoc
        // create/update path), so validate them against the document's declared schemes the same way the
        // document-level requirements are validated (scheme must exist; scope rules per scheme type).
        if (request.getBieForOasDocList() != null) {
            boolean hasOverride = request.getBieForOasDocList().stream()
                    .anyMatch(b -> b != null && b.isSecurityOverridden()
                            && b.getSecurityRequirements() != null && !b.getSecurityRequirements().isEmpty());
            if (hasOverride) {
                OasDoc oasDoc = query(requester).getOasDoc(
                        new GetOasDocRequest(requester).withOasDocId(request.getOasDocId())).getOasDoc();
                List<OasSecurityScheme> schemes = (oasDoc == null) ? null : oasDoc.getSecuritySchemes();
                for (BieForOasDoc bieForOasDoc : request.getBieForOasDocList()) {
                    if (bieForOasDoc != null && bieForOasDoc.isSecurityOverridden()) {
                        try {
                            validateSecurityRequirements(schemes, bieForOasDoc.getSecurityRequirements());
                        } catch (IllegalArgumentException e) {
                            violations.add(new OasDocViolation(OasDocViolation.Scope.OPERATION,
                                    bieForOasDoc.getOasOperationId() == null ? null : bieForOasDoc.getOasOperationId().value(),
                                    bieForOasDoc.getMessageBody(), "securityRequirements", e.getMessage()));
                        }
                    }
                }
            }
        }

        violations.addAll(operationIdViolations(command(requester), request.getOasDocId(), submittedOperationIds(request),
                submittedEndpoints(request)));
        violations.addAll(bodySlotViolations(command(requester), request.getOasDocId(), request));
        violations.addAll(newSplitViolations(command(requester).findOperationEndpoints(request.getOasDocId()),
                request.getBieForOasDocList()));
        if (!violations.isEmpty()) {
            throw new OasDocViolationException(violations);
        }

        UpdateBieForOasDocResponse response =
                bieForOasDocCommand(requester).updateBieForOasDoc(request);
        return response;
    }

    /**
     * Issue #1347: document-level "apply Error Response Body Type to all operations". The Endpoint
     * Details grid is server-paginated, so this operates on ALL of the document's operations (not just a
     * page). NONE / PROBLEM_DETAILS apply to every operation regardless of release; CONFIRM_MESSAGE
     * applies to the chosen release's operations plus bodyless operations (operations in other releases
     * are left unchanged, since a ConfirmMessage BIE is release-bound).
     */
    @Transactional
    public BulkUpdateErrorResponseResponse bulkUpdateErrorResponse(ScoreUser requester,
                                                                   BulkUpdateErrorResponseRequest request) {
        if (request.getOasDocId() == null) {
            throw new IllegalArgumentException("`oasDocId` parameter must not be null.");
        }
        List<OperationErrorResponseAssignment> assignments = resolveBulkAssignments(requester,
                request.getOasDocId(), request.getErrorResponseBodyType(),
                request.getReleaseId(), request.getConfirmTopLevelAsbiepId());
        return bieForOasDocCommand(requester).bulkUpdateErrorResponse(request.getOasDocId(), assignments);
    }

    // Issue #1347: which operations get which value for a bulk apply — delegated to the pure policy.
    private List<OperationErrorResponseAssignment> resolveBulkAssignments(ScoreUser requester, OasDocId oasDocId,
                                                                          String bodyType, BigInteger releaseId,
                                                                          BigInteger confirmTopLevelAsbiepId) {
        List<OperationErrorResponseSummary> rows = bieForOasDocQuery(requester).getOperationErrorResponseSummaries(oasDocId);
        return ErrorResponseBulkPolicy.resolveBulkAssignments(
                releasesByOperation(rows), bodyType, releaseId, confirmTopLevelAsbiepId);
    }

    // Issue #1347: group summary rows by oas_operation_id -> the set of (non-null) release ids of its
    // bodies. An operation with an empty set is bodyless (#1730).
    private Map<BigInteger, Set<BigInteger>> releasesByOperation(List<OperationErrorResponseSummary> rows) {
        Map<BigInteger, Set<BigInteger>> releasesByOp = new LinkedHashMap<>();
        for (OperationErrorResponseSummary row : rows) {
            if (row.getOasOperationId() == null) {
                continue;
            }
            Set<BigInteger> releases = releasesByOp.computeIfAbsent(row.getOasOperationId(), k -> new HashSet<>());
            if (row.getReleaseId() != null) {
                releases.add(row.getReleaseId());
            }
        }
        return releasesByOp;
    }

    /**
     * Issue #1347: a newly-created operation inherits the document's prevailing error-response body type.
     * <ul>
     *   <li>All existing operations PROBLEM_DETAILS -> PROBLEM_DETAILS.</li>
     *   <li>All existing operations CONFIRM_MESSAGE -> the ConfirmMessage BIE of the new operation's own
     *       release (for a BIE-backed op), or the single doc-wide ConfirmMessage (for a bodyless op),
     *       but only when that BIE is unambiguous; otherwise No Response Body.</li>
     *   <li>Otherwise (all NONE, or a mix) -> No Response Body (the DB default, so nothing is written).</li>
     * </ul>
     * The new operation's own release is read from its just-created rows, so no separate BIE-release
     * lookup is needed.
     */
    private void applyInheritedErrorResponse(ScoreUser requester, OasDocId oasDocId, OasOperationId newOasOperationId) {
        if (newOasOperationId == null) {
            return;
        }
        BigInteger newOpId = newOasOperationId.value();
        List<OperationErrorResponseSummary> rows =
                bieForOasDocQuery(requester).getOperationErrorResponseSummaries(oasDocId);

        Set<BigInteger> newOpReleases = new HashSet<>();
        Map<BigInteger, String> typeByOp = new LinkedHashMap<>();
        Map<BigInteger, BigInteger> confirmByOp = new LinkedHashMap<>();
        Map<BigInteger, Set<BigInteger>> releasesByOp = new LinkedHashMap<>();
        for (OperationErrorResponseSummary row : rows) {
            if (row.getOasOperationId() == null) {
                continue;
            }
            BigInteger opId = row.getOasOperationId();
            BigInteger releaseId = row.getReleaseId();
            if (opId.equals(newOpId)) {
                if (releaseId != null) {
                    newOpReleases.add(releaseId);
                }
                continue;
            }
            typeByOp.put(opId, row.getErrorResponseBodyType());
            if (row.getConfirmTopLevelAsbiepId() != null) {
                confirmByOp.put(opId, row.getConfirmTopLevelAsbiepId());
            }
            Set<BigInteger> releases = releasesByOp.computeIfAbsent(opId, k -> new HashSet<>());
            if (releaseId != null) {
                releases.add(releaseId);
            }
        }

        ErrorResponseBulkPolicy.Inherited inherited =
                ErrorResponseBulkPolicy.computeInherited(typeByOp, confirmByOp, releasesByOp, newOpReleases);
        if (OpenAPIErrorResponseBodyType.from(inherited.bodyType()) == OpenAPIErrorResponseBodyType.NONE) {
            return; // No Response Body -> the new operation already defaults to NONE
        }
        bieForOasDocCommand(requester).bulkUpdateErrorResponse(oasDocId,
                List.of(new OperationErrorResponseAssignment(newOpId, inherited.bodyType(),
                        inherited.confirmTopLevelAsbiepId())));
    }

    @Transactional
    public GetOasOperationResponse getOasOperation(ScoreUser requester, GetOasOperationRequest request) {
        GetOasOperationResponse response = query(requester).getOasOperation(request);
        return response;
    }

    @Transactional
    public GetOasRequestTableResponse getOasRequestTable(ScoreUser requester, GetOasRequestTableRequest request) {
        GetOasRequestTableResponse response = query(requester).getOasRequestTable(request);
        return response;
    }

    @Transactional
    public GetOasResponseTableResponse getOasResponseTable(ScoreUser requester, GetOasResponseTableRequest request) {
        GetOasResponseTableResponse response = query(requester).getOasResponseTable(request);
        return response;
    }

    @Transactional
    public GetAssignedOasTagResponse getAssignedOasTag(ScoreUser requester, GetAssignedOasTagRequest request) {
        GetAssignedOasTagResponse response = bieForOasDocQuery(requester).getAssignedOasTag(request);
        return response;
    }
}
