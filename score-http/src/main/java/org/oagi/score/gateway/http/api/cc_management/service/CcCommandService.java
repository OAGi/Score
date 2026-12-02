package org.oagi.score.gateway.http.api.cc_management.service;

import org.oagi.score.gateway.http.common.util.DenUtils;
import jakarta.annotation.Nullable;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.acc.AccCreateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.acc.AccUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.ascc.AsccCreateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.ascc.AsccUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.asccp.*;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.bcc.BccCreateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.bcc.BccUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.bccp.BccpCreateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.bccp.BccpUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.dt.DtCreateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.dt.DtUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.dt_sc.DtScUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.model.*;
import org.oagi.score.gateway.http.api.cc_management.model.acc.*;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.ascc.AsccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpDetailsRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpType;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.EntityType;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpDetailsRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.*;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScAwdPriId;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.repository.AccQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.DtQueryRepository;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.api.graph.model.CoreComponentGraphContext;
import org.oagi.score.gateway.http.api.graph.model.Node;
import org.oagi.score.gateway.http.api.graph.repository.GraphContextRepository;
import org.oagi.score.gateway.http.api.log_management.model.LogAction;
import org.oagi.score.gateway.http.api.log_management.model.LogNotFoundException;
import org.oagi.score.gateway.http.api.log_management.model.LogId;
import org.oagi.score.gateway.http.api.log_management.model.LogUtils;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseState;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.tag_management.model.TagSummaryRecord;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.common.util.StringUtils;
import org.oagi.score.gateway.http.common.util.Utility;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.apache.commons.lang3.StringUtils.compare;
import static org.oagi.score.gateway.http.api.cc_management.model.acc.OagisComponentType.Extension;
import static org.oagi.score.gateway.http.api.cc_management.model.acc.OagisComponentType.UserExtensionGroup;
import static org.oagi.score.gateway.http.api.log_management.model.LogAction.Modified;
import static org.springframework.util.StringUtils.hasLength;

@Service
@Transactional
public class CcCommandService {

    private final Logger logger = LoggerFactory.getLogger(getClass());

    @Autowired
    private RepositoryFactory repositoryFactory;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private GraphContextRepository graphContextRepository;

    @Autowired
    private ComponentStateChangeEventPublisher stateChangeEventPublisher;

    public AccManifestId createAcc(ScoreUser requester, AccCreateRequest request) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        assertReleaseIsPublished(requester, request.releaseId());
        ReleaseSummaryRecord targetRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(request.releaseId());
        if (targetRelease == null) {
            throw new IllegalArgumentException("Target release does not exist.");
        }
        if (request.basedAccManifestId() != null) {
            AccSummaryRecord basedAcc = repositoryFactory.accQueryRepository(requester)
                    .getAccSummary(request.basedAccManifestId());
            if (basedAcc == null) {
                throw new IllegalArgumentException("Base ACC does not exist.");
            }
            assertReferencedReleaseAllowed(
                    requester,
                    targetRelease,
                    basedAcc.release(),
                    "The base ACC",
                    "the target release",
                    "a base ACC");
        }

        var command = repositoryFactory.accCommandRepository(requester);

        AccManifestId accManifestId = command.create(
                request.releaseId(),
                request.basedAccManifestId(),
                request.initialObjectClassTerm(),
                request.initialComponentType(),
                request.initialType(),
                request.initialDefinition(),
                request.namespaceId());
        if (accManifestId != null) {
            makeLog(requester, accManifestId, LogAction.Added);

            if (hasLength(request.tag())) {
                TagSummaryRecord tag = repositoryFactory.tagQueryRepository(requester).getTagSummaryByName(request.tag());
                if (tag != null) {
                    repositoryFactory.tagCommandRepository(requester).addTag(tag.tagId(), accManifestId);
                }
            }
        }

        return accManifestId;
    }

    private void assertReferencedReleaseAllowed(
            ScoreUser requester,
            ReleaseSummaryRecord targetRelease,
            ReleaseSummaryRecord referencedRelease,
            String referencedLabel,
            String targetLabel,
            String selectionPhrase) {

        if (targetRelease == null || referencedRelease == null) {
            throw new IllegalArgumentException("Referenced release information is missing.");
        }

        if (targetRelease.libraryId().equals(referencedRelease.libraryId())) {
            if (!targetRelease.releaseId().equals(referencedRelease.releaseId())) {
                throw new IllegalArgumentException(
                        referencedLabel + " must belong to the same release as " + targetLabel
                                + " when both components are in the same library. "
                                + "Please choose " + selectionPhrase + " from the target release and try again.");
            }
            return;
        }

        // The lists the user picks from hold the releases included directly or through other dependencies.
        boolean allowed = repositoryFactory.releaseQueryRepository(requester)
                .getIncludedReleaseSummaryList(targetRelease.releaseId()).stream()
                .anyMatch(included -> included.releaseId().equals(referencedRelease.releaseId()));
        if (!allowed) {
            throw new IllegalArgumentException(
                    referencedLabel + " must come from a release that " + targetLabel
                            + " depends on, directly or through another dependency, "
                            + "when the components are in different libraries. "
                            + "Please choose " + selectionPhrase
                            + " from one of the releases the target release includes and try again.");
        }
    }

    /**
     * The value constraint requested by a BCC/BCCP update. A request that carries neither a Default nor a Fixed Value
     * yields an empty constraint (not null), so that the stored values are cleared instead of left untouched.
     */
    static ValueConstraint valueConstraintOf(String defaultValue, String fixedValue) {
        return hasLength(fixedValue) ?
                new ValueConstraint(null, fixedValue) :
                new ValueConstraint(hasLength(defaultValue) ? defaultValue : null, null);
    }

    private void makeLog(ScoreUser requester, AccManifestId accManifestId, LogAction action) {
        makeLog(requester, accManifestId, action, LogUtils.generateHash());
    }

    private void makeLog(ScoreUser requester, AccManifestId accManifestId, LogAction action, String logHash) {
        AccDetailsRecord accDetailsRecord = repositoryFactory.accQueryRepository(requester)
                .getAccDetails(accManifestId);
        LogId logId = repositoryFactory.logCommandRepository(requester)
                .create(accDetailsRecord, action, logHash);

        repositoryFactory.accCommandRepository(requester).updateLogId(accManifestId, logId);
    }

    /**
     * The endpoint-facing append may only change a WIP ACC owned by the requester (or by anyone, for an
     * administrator), like every other update of an ACC. The overloads taking a log action are used by the
     * internal flows, such as user extensions, that legitimately append to an ACC of another user.
     */
    private void assertAccAppendable(ScoreUser requester, AccManifestId accManifestId) {
        AccSummaryRecord acc = repositoryFactory.accQueryRepository(requester).getAccSummary(accManifestId);
        if (acc == null) {
            throw new IllegalArgumentException("Source ACC does not exist.");
        }
        if (CcState.WIP != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be updated " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be updated.");
        }
        if (!requester.isAdministrator() && !acc.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }
    }

    /**
     * A refactor moves an association into the destination ACC, which changes its content. An administrator can
     * change the state of a core component but not its structure (that needs the ownership to be transferred
     * first), so the destination must be a WIP ACC owned by the requester. Called before anything is discarded
     * so a rejected request changes nothing.
     */
    private void assertAccRefactorDestination(ScoreUser requester, AccManifestId accManifestId) {
        AccSummaryRecord acc = repositoryFactory.accQueryRepository(requester).getAccSummary(accManifestId);
        if (acc == null) {
            throw new IllegalArgumentException("Destination ACC does not exist.");
        }
        if (CcState.WIP != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be updated " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be updated.");
        }
        if (!acc.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }
    }

    public AsccManifestId createAscc(
            ScoreUser requester, AsccCreateRequest request) {
        if (requester != null && request != null) {
            assertAccAppendable(requester, request.accManifestId());
        }
        return createAscc(requester, request, LogAction.Modified, LogUtils.generateHash(), false);
    }

    public AsccManifestId createAscc(
            ScoreUser requester, AsccCreateRequest request, LogAction logAction, String logHash, boolean skipDependencyCheck) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        if (logAction == null) {
            throw new IllegalArgumentException("'logAction' must not be null.");
        }

        var accQuery = repositoryFactory.accQueryRepository(requester);

        AccSummaryRecord fromAcc = accQuery.getAccSummary(request.accManifestId());
        if (fromAcc == null) {
            throw new IllegalArgumentException("Source ACC does not exist.");
        }

        var asccpQuery = repositoryFactory.asccpQueryRepository(requester);

        AsccpSummaryRecord toAsccp = asccpQuery.getAsccpSummary(request.asccpManifestId());
        if (toAsccp == null) {
            throw new IllegalArgumentException("Target ASCCP does not exist.");
        }
        if (toAsccp.state() == CcState.Deleted) {
            throw new IllegalArgumentException("A deleted ASCCP cannot be appended.");
        }
        assertReferencedReleaseAllowed(
                requester,
                fromAcc.release(),
                toAsccp.release(),
                "The target ASCCP",
                "the source ACC",
                "an ASCCP");

        // ASCCP.reusable_indicator means "this ASCCP may be referenced by more
        // than one ASCC". When the indicator is false, the first ASCC reference
        // is still allowed; only subsequent references must be rejected.
        if (!toAsccp.reusable()) {
            List<AsccSummaryRecord> existingReferences =
                    accQuery.getAsccSummaryList(request.asccpManifestId());
            if (!existingReferences.isEmpty()) {
                throw new IllegalArgumentException(
                        "Target ASCCP is not reusable and already has "
                                + existingReferences.size() + " ASCC reference(s).");
            }
        }

        if (toAsccp.type() == AsccpType.Extension) {
            if (accQuery.getAsccSummaryList(fromAcc.accManifestId()).stream()
                    .map(e -> asccpQuery.getAsccpSummary(e.toAsccpManifestId()))
                    .filter(e -> e.type() == AsccpType.Extension)
                    .count() > 0) {
                throw new IllegalArgumentException("This ACC already has Extension ASCCP.");
            }
        }

        AsccManifestId asccManifestId = repositoryFactory.accCommandRepository(requester)
                .createAscc(request.accManifestId(), request.asccpManifestId(), request.pos(), request.cardinality(), skipDependencyCheck);
        if (logAction != null) {
            makeLog(requester, fromAcc.accManifestId(), logAction, logHash);
        }

        return asccManifestId;
    }

    public BccManifestId createBcc(
            ScoreUser requester, BccCreateRequest request) {
        if (requester != null && request != null) {
            assertAccAppendable(requester, request.accManifestId());
        }
        return createBcc(requester, request, LogAction.Modified, LogUtils.generateHash(), false);
    }

    public BccManifestId createBcc(
            ScoreUser requester, BccCreateRequest request, LogAction logAction, String logHash, boolean skipDependencyCheck) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        if (logAction == null) {
            throw new IllegalArgumentException("'logAction' must not be null.");
        }

        var accQuery = repositoryFactory.accQueryRepository(requester);

        AccSummaryRecord fromAcc = accQuery.getAccSummary(request.accManifestId());
        if (fromAcc == null) {
            throw new IllegalArgumentException("Source ACC does not exist.");
        }

        var bccpQuery = repositoryFactory.bccpQueryRepository(requester);

        BccpSummaryRecord toBccp = bccpQuery.getBccpSummary(request.bccpManifestId());
        if (toBccp == null) {
            throw new IllegalArgumentException("Target BCCP does not exist.");
        }
        if (toBccp.state() == CcState.Deleted) {
            throw new IllegalArgumentException("A deleted BCCP cannot be appended.");
        }
        assertReferencedReleaseAllowed(
                requester,
                fromAcc.release(),
                toBccp.release(),
                "The target BCCP",
                "the source ACC",
                "a BCCP");

        BccManifestId bccManifestId = repositoryFactory.accCommandRepository(requester)
                .createBcc(request.accManifestId(), request.bccpManifestId(),
                        request.pos(), request.cardinality(), skipDependencyCheck);
        if (logAction != null) {
            makeLog(requester, fromAcc.accManifestId(), logAction, logHash);
        }

        return bccManifestId;
    }

    public AsccpManifestId createAsccp(ScoreUser requester, AsccpCreateRequest request) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        assertReleaseIsPublished(requester, request.releaseId());
        ReleaseSummaryRecord targetRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(request.releaseId());
        if (targetRelease == null) {
            throw new IllegalArgumentException("Target release does not exist.");
        }

        AccSummaryRecord roleOfAcc = repositoryFactory.accQueryRepository(requester)
                .getAccSummary(request.roleOfAccManifestId());
        if (roleOfAcc == null) {
            throw new IllegalArgumentException("Role ACC does not exist.");
        }
        assertReferencedReleaseAllowed(
                requester,
                targetRelease,
                roleOfAcc.release(),
                "The role ACC",
                "the target release",
                "a role ACC");
        if (roleOfAcc.isAbstract()) {
            throw new IllegalArgumentException("An abstract ACC cannot be used to create a new ASCCP.");
        }
        if (roleOfAcc.state() == CcState.Deleted) {
            throw new IllegalArgumentException("A deleted ACC cannot be used to create a new ASCCP.");
        }

        var command = repositoryFactory.asccpCommandRepository(requester);

        AsccpManifestId asccpManifestId = command.create(
                request.releaseId(),
                request.roleOfAccManifestId(),
                request.initialPropertyTerm(),
                request.asccpType(),
                request.reusable(),
                request.initialState(),
                request.namespaceId(),
                request.definition());
        if (asccpManifestId != null) {
            makeLog(requester, asccpManifestId, LogAction.Added);

            if (hasLength(request.tag())) {
                TagSummaryRecord tag = repositoryFactory.tagQueryRepository(requester).getTagSummaryByName(request.tag());
                if (tag != null) {
                    repositoryFactory.tagCommandRepository(requester).addTag(tag.tagId(), asccpManifestId);
                }
            }
        }

        return asccpManifestId;
    }

    private void makeLog(ScoreUser requester, AsccpManifestId asccpManifestId, LogAction action) {
        AsccpDetailsRecord asccpDetailsRecord = repositoryFactory.asccpQueryRepository(requester)
                .getAsccpDetails(asccpManifestId);
        LogId logId = repositoryFactory.logCommandRepository(requester)
                .create(asccpDetailsRecord, action);
        repositoryFactory.asccpCommandRepository(requester).updateLogId(asccpManifestId, logId);
    }

    public CreateOagisBodResponse createOagisBod(
            ScoreUser requester, CreateOagisBodRequest request) {

        if (!requester.isDeveloper()) {
            throw new IllegalArgumentException();
        }

        var query = repositoryFactory.asccpQueryRepository(requester);

        List<AsccpManifestId> bodManifestIdList = new ArrayList();
        for (AsccpManifestId verbManifestId : request.verbManifestIdList()) {
            for (AsccpManifestId nounManifestId : request.nounManifestIdList()) {
                AsccpSummaryRecord verb = query.getAsccpSummary(verbManifestId);
                AsccpSummaryRecord noun = query.getAsccpSummary(nounManifestId);

                if (verb.namespaceId() == null) {
                    throw new IllegalArgumentException("'" + verb.propertyTerm() + "' dose not have a namespace.");
                }

                if (noun.namespaceId() == null) {
                    throw new IllegalArgumentException("'" + noun.propertyTerm() + "' dose not have a namespace.");
                }

                ReleaseId releaseId = verb.release().releaseId();
                NamespaceId verbNamespaceId = verb.namespaceId();

                AccManifestId dataAreaAccManifestId = createAcc(requester, AccCreateRequest.builder(releaseId)
                        .initialObjectClassTerm(String.join(" ", Arrays.asList(verb.propertyTerm(), noun.propertyTerm(), "Data Area")))
                        .namespaceId(verbNamespaceId)
                        .build());

                createAscc(requester, AsccCreateRequest.builder(dataAreaAccManifestId, verbManifestId)
                        .cardinalityMin(1)
                        .cardinalityMax(1)
                        .build());

                createAscc(requester, AsccCreateRequest.builder(dataAreaAccManifestId, nounManifestId)
                        .cardinalityMin(1)
                        .cardinalityMax(-1)
                        .build());

                String name = String.join(" ", Arrays.asList(verb.propertyTerm(), noun.propertyTerm()))
                        .replaceAll(" ", "");
                String dataAreaDefinition = "Is where the information that the BOD message carries is provided, in this case " + name + ". The information consists of a Verb and one or more Nouns. The verb (" + verb.propertyTerm().replaceAll(" ", "") + ") indicates the action to be performed on the Noun (" + noun.propertyTerm().replaceAll(" ", "") + ").";
                String dataAreaDefinitionSource = "http://www.openapplications.org/oagis/10";

                AsccpCreateRequest dataAreaAsccpRequest = AsccpCreateRequest.builder(releaseId, dataAreaAccManifestId)
                        .initialPropertyTerm("Data Area")
                        .asccpType(AsccpType.DataArea)
                        .reusable(false)
                        .namespaceId(verbNamespaceId)
                        .definition(new Definition(dataAreaDefinition, dataAreaDefinitionSource))
                        .build();

                AsccpManifestId dataAreaAsccpManifestId = createAsccp(requester, dataAreaAsccpRequest);

                AccSummaryRecord bodAcc = repositoryFactory.accQueryRepository(requester)
                        .getAccSummaryList(List.of(releaseId), "Business Object Document")
                        .stream().findAny().orElse(null);
                if (bodAcc == null) {
                    throw new IllegalStateException("'Business Object Document' ACC not found.");
                }

                var bodCreateRequest = AccCreateRequest.builder(releaseId)
                        .basedAccManifestId(bodAcc.accManifestId())
                        .initialObjectClassTerm(String.join(" ", Arrays.asList(verb.propertyTerm(), noun.propertyTerm())))
                        .namespaceId(verbNamespaceId)
                        .build();
                AccManifestId bodAccManifestId = createAcc(requester, bodCreateRequest);

                createAscc(requester, AsccCreateRequest.builder(bodAccManifestId, dataAreaAsccpManifestId)
                        .cardinalityMin(1)
                        .cardinalityMax(1)
                        .build());

                AsccpCreateRequest bodAsccpRequest = AsccpCreateRequest.builder(releaseId, bodAccManifestId)
                        .initialPropertyTerm(bodCreateRequest.initialObjectClassTerm())
                        .namespaceId(verbNamespaceId)
                        .tag("BOD")
                        .build();
                AsccpManifestId bodAsccpManifestId = createAsccp(requester, bodAsccpRequest);
                bodManifestIdList.add(bodAsccpManifestId);
            }
        }

        return new CreateOagisBodResponse(bodManifestIdList);
    }

    public CreateOagisVerbResponse createOagisVerb(
            ScoreUser requester, CreateOagisVerbRequest request) {

        if (!requester.isDeveloper()) {
            throw new IllegalArgumentException();
        }

        AccSummaryRecord verbAcc = repositoryFactory.accQueryRepository(requester)
                .getAccSummary(request.basedVerbAccManifestId());

        ReleaseId releaseId = verbAcc.release().releaseId();
        if (verbAcc.namespaceId() == null) {
            throw new IllegalArgumentException("'" + verbAcc.objectClassTerm() + "' dose not have Namespace Id.");
        }
        NamespaceId namespaceId = verbAcc.namespaceId();

        AccManifestId verbAccManifestId = createAcc(requester, AccCreateRequest.builder(releaseId)
                .basedAccManifestId(request.basedVerbAccManifestId())
                .initialObjectClassTerm(verbAcc.objectClassTerm())
                .namespaceId(namespaceId)
                .build());

        AsccpCreateRequest verbAsccpRequest = AsccpCreateRequest.builder(releaseId, verbAccManifestId)
                .initialPropertyTerm(verbAcc.objectClassTerm())
                .namespaceId(namespaceId)
                .tag("Verb")
                .build();

        AsccpManifestId verbAsccpManifestId = createAsccp(requester, verbAsccpRequest);
        return new CreateOagisVerbResponse(verbAsccpManifestId);
    }

    public BccpManifestId createBccp(ScoreUser requester, BccpCreateRequest request) {
        assertReleaseIsPublished(requester, request.releaseId());
        ReleaseSummaryRecord targetRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(request.releaseId());
        if (targetRelease == null) {
            throw new IllegalArgumentException("Target release does not exist.");
        }
        DtSummaryRecord bdt = repositoryFactory.dtQueryRepository(requester).getDtSummary(request.basedDtManifestId());
        if (bdt == null) {
            throw new IllegalArgumentException("Target BDT does not exist.");
        }
        assertReferencedReleaseAllowed(
                requester,
                targetRelease,
                bdt.release(),
                "The target BDT",
                "the target release",
                "a BDT");
        assertIsBdt(bdt);

        var command = repositoryFactory.bccpCommandRepository(requester);

        BccpManifestId bccpManifestId = command.create(
                request.releaseId(),
                request.basedDtManifestId(),
                request.initialPropertyTerm());
        if (bccpManifestId != null) {
            makeLog(requester, bccpManifestId, LogAction.Added);

            if (hasLength(request.tag())) {
                TagSummaryRecord tag = repositoryFactory.tagQueryRepository(requester).getTagSummaryByName(request.tag());
                if (tag != null) {
                    repositoryFactory.tagCommandRepository(requester).addTag(tag.tagId(), bccpManifestId);
                }
            }
        }

        return bccpManifestId;
    }

    private void makeLog(ScoreUser requester, BccpManifestId bccpManifestId, LogAction action) {
        BccpDetailsRecord bccpDetailsRecord = repositoryFactory.bccpQueryRepository(requester)
                .getBccpDetails(bccpManifestId);
        LogId logId = repositoryFactory.logCommandRepository(requester)
                .create(bccpDetailsRecord, action);
        repositoryFactory.bccpCommandRepository(requester).updateLogId(bccpManifestId, logId);
    }

    public DtManifestId createDt(ScoreUser requester, DtCreateRequest request) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        assertReleaseIsPublished(requester, request.releaseId());
        ReleaseSummaryRecord targetRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(request.releaseId());
        if (targetRelease == null) {
            throw new IllegalArgumentException("Target release does not exist.");
        }
        DtSummaryRecord basedDt = repositoryFactory.dtQueryRepository(requester)
                .getDtSummary(request.basedDtManifestId());
        if (basedDt == null) {
            throw new IllegalArgumentException("Base DT does not exist.");
        }
        assertReferencedReleaseAllowed(
                requester,
                targetRelease,
                basedDt.release(),
                "The base DT",
                "the target release",
                "a base DT");

        var command = repositoryFactory.dtCommandRepository(requester);
        DtManifestId dtManifestId = command.create(request.releaseId(), request.basedDtManifestId());
        if (dtManifestId != null) {
            makeLog(requester, dtManifestId, LogAction.Added);

            if (hasLength(request.tag())) {
                TagSummaryRecord tag = repositoryFactory.tagQueryRepository(requester).getTagSummaryByName(request.tag());
                if (tag != null) {
                    repositoryFactory.tagCommandRepository(requester).addTag(tag.tagId(), dtManifestId);
                }
            }
        }

        return dtManifestId;
    }

    private void makeLog(ScoreUser requester, DtManifestId dtManifestId, LogAction action) {
        DtDetailsRecord dtDetailsRecord = repositoryFactory.dtQueryRepository(requester)
                .getDtDetails(dtManifestId);
        LogId logId = repositoryFactory.logCommandRepository(requester)
                .create(dtDetailsRecord, action);
        repositoryFactory.dtCommandRepository(requester).updateLogId(dtManifestId, logId);
    }

    public AccManifestId createAccExtension(ScoreUser requester, AccManifestId accManifestId) {

        var accQueryRepository = repositoryFactory.accQueryRepository(requester);
        AccDetailsRecord acc = accQueryRepository.getAccDetails(accManifestId);

        if (!hasLength(acc.objectClassTerm())) {
            throw new IllegalArgumentException("Object Class Term is required.");
        }

        if (acc.namespace() == null) {
            throw new IllegalArgumentException("Namespace is required.");
        }

        ReleaseId releaseId = acc.release().releaseId();

        AccSummaryRecord allExtension
                = accQueryRepository.getAllExtensionAccManifest(releaseId);

        // create extension ACC
        AccManifestId extensionAccManifestId = createAcc(requester, AccCreateRequest.builder(releaseId)
                .basedAccManifestId(allExtension.accManifestId())
                .initialObjectClassTerm(acc.objectClassTerm() + " Extension")
                .initialComponentType(Extension)
                .initialType(AccType.Extension)
                .namespaceId((acc.namespace() != null) ? acc.namespace().namespaceId() : null)
                .build());

        // create extension ASCCP

        String extensionAsccpDefintion = "Allows the user of OAGIS to extend the specification in order to " +
                "provide additional information that is not captured in OAGIS.";
        String extensionAsccpDefintionSource = "http://www.openapplications.org/oagis/10/platform/2";

        AsccpCreateRequest asccpCreateRequest = AsccpCreateRequest.builder(releaseId, extensionAccManifestId)
                .initialPropertyTerm("Extension")
                .asccpType(AsccpType.Extension)
                .reusable(false)
                .namespaceId((acc.namespace() != null) ? acc.namespace().namespaceId() : null)
                .definition(new Definition(extensionAsccpDefintion, extensionAsccpDefintionSource))
                .build();

        AsccpManifestId extensionAsccpManifestId = createAsccp(requester, asccpCreateRequest);

        // create ASCC between extension ACC and extension ASCCP
        createAscc(requester, AsccCreateRequest.builder(accManifestId, extensionAsccpManifestId)
                .build());

        return accManifestId;
    }

    private void assertReleaseIsPublished(ScoreUser requester, ReleaseId releaseId) {
        ReleaseSummaryRecord release =
                repositoryFactory.releaseQueryRepository(requester).getReleaseSummary(releaseId);
        if (release.state() != ReleaseState.Published) {
            throw new IllegalStateException("'" + release.state() + "' Release cannot be modified.");
        }
    }

    public List<AccManifestId> updateAccList(ScoreUser requester, List<AccUpdateRequest> requestList) {
        if (requestList == null || requestList.isEmpty()) {
            return Collections.emptyList();
        }

        List<AccManifestId> updatedAccManifestIdList = new ArrayList<>();
        for (AccUpdateRequest request : requestList) {
            if (updateAcc(requester, request)) {
                updatedAccManifestIdList.add(request.accManifestId());
            }
        }
        return updatedAccManifestIdList;
    }

    public boolean updateAcc(ScoreUser requester, AccUpdateRequest request) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        AccSummaryRecord acc = query.getAccSummary(request.accManifestId());

        if (CcState.WIP != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be updated " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be updated.");
        }

        if (!requester.isAdministrator() && !acc.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        var command = repositoryFactory.accCommandRepository(requester);
        boolean updated = command.update(request.accManifestId(),
                request.objectClassTerm(),
                request.componentType(),
                request.isAbstract(),
                request.deprecated(),
                request.namespaceId(),
                new Definition(request.definition(), request.definitionSource()));
        if (updated) {
            makeLog(requester, request.accManifestId(), LogAction.Modified);

            // Do not sync data b/w ACC and Extension components #916
//            if (hasExtensionAssociation(requester, ccAccNode.getManifestId())) {
//                updateExtensionComponentProperties(requester, detail);
//            }
            if (acc.componentType() == OagisComponentType.UserExtensionGroup) {
                updateUserExtensionNamespace(requester, acc.accManifestId());
            }
        }

        return updated;
    }

    private boolean updateUserExtensionNamespace(ScoreUser requester, AccManifestId accManifestId) {
        if (accManifestId == null) {
            return false;
        }

        AccSummaryRecord acc = repositoryFactory.accQueryRepository(requester).getAccSummary(accManifestId);
        if (acc.namespaceId() == null) {
            return false;
        }

        boolean updated = false;
        for (AsccpSummaryRecord asccp : repositoryFactory.asccpQueryRepository(requester).getAsccpSummaryList(accManifestId)) {
            updated = repositoryFactory.asccpCommandRepository(requester)
                    .updateNamespace(asccp.asccpManifestId(), acc.namespaceId());
        }
        return updated;
    }

    public List<AsccManifestId> updateAsccList(ScoreUser requester, List<AsccUpdateRequest> requestList) {
        if (requestList == null || requestList.isEmpty()) {
            return Collections.emptyList();
        }

        List<AsccManifestId> updatedAsccManifestId = new ArrayList<>();
        for (AsccUpdateRequest request : requestList) {
            if (updateAscc(requester, request)) {
                updatedAsccManifestId.add(request.asccManifestId());
            }
        }
        return updatedAsccManifestId;
    }

    public List<AsccpManifestId> updateAsccpList(ScoreUser requester, List<AsccpUpdateRequest> requestList) {
        if (requestList == null || requestList.isEmpty()) {
            return Collections.emptyList();
        }

        List<AsccpManifestId> updatedAsccpManifestIdList = new ArrayList<>();
        for (AsccpUpdateRequest request : requestList) {
            if (updateAsccp(requester, request)) {
                updatedAsccpManifestIdList.add(request.asccpManifestId());
            }
        }
        return updatedAsccpManifestIdList;
    }

    public boolean updateAscc(ScoreUser requester, AsccUpdateRequest request) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        AsccSummaryRecord ascc = query.getAsccSummary(request.asccManifestId());
        if (ascc == null) {
            return false;
        }
        AccSummaryRecord acc = query.getAccSummary(ascc.fromAccManifestId());
        if (acc == null) {
            return false;
        }

        if (CcState.WIP != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be updated " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be updated.");
        }

        if (!requester.isAdministrator() && !acc.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        var command = repositoryFactory.accCommandRepository(requester);
        boolean updated = command.update(request.asccManifestId(),
                (request.cardinalityMin() != null || request.cardinalityMax() != null) ?
                        new Cardinality(request.cardinalityMin(), request.cardinalityMax()) : null,
                request.deprecated(),
                new Definition(request.definition(), request.definitionSource()));
        if (updated) {
            makeLog(requester, acc.accManifestId(), LogAction.Modified);
        }

        return updated;
    }

    private boolean updateAsccp(ScoreUser requester, AsccpUpdateRequest request) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        var query = repositoryFactory.asccpQueryRepository(requester);
        AsccpSummaryRecord asccp = query.getAsccpSummary(request.asccpManifestId());
        if (CcState.WIP != asccp.state()) {
            throw new IllegalArgumentException("The ASCCP '" + asccp.den() + "' cannot be updated " +
                    "because it is in the '" + asccp.state() + "' state. "
                    + "Only ASCCPs in the 'WIP' state can be updated.");
        }

        if (!requester.isAdministrator() && !asccp.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        // A non-reusable ASCCP may be referenced by one ASCC at most, so it cannot become one while more refer to it.
        if (asccp.reusable() && Boolean.FALSE.equals(request.reusable())) {
            int numOfReferences = repositoryFactory.accQueryRepository(requester)
                    .getAsccSummaryList(request.asccpManifestId()).size();
            if (numOfReferences > 1) {
                throw new IllegalArgumentException("The ASCCP '" + asccp.den() + "' cannot be set to non-reusable "
                        + "because it has " + numOfReferences + " ASCC reference(s).");
            }
        }

        var command = repositoryFactory.asccpCommandRepository(requester);
        boolean updated = command.update(request.asccpManifestId(),
                request.propertyTerm(),
                request.reusable(),
                request.deprecated(),
                request.nillable(),
                request.namespaceId(),
                new Definition(request.definition(), request.definitionSource()));
        if (updated) {
            makeLog(requester, asccp.asccpManifestId(), LogAction.Modified);

            if (compare(asccp.propertyTerm(), request.propertyTerm()) != 0) {
                // propagate DEN changes
                var accQuery = repositoryFactory.accQueryRepository(requester);
                var accCommand = repositoryFactory.accCommandRepository(requester);
                for (AsccSummaryRecord ascc : accQuery.getAsccSummaryList(asccp.asccpManifestId())) {
                    accCommand.syncDen(ascc.asccManifestId());
                    makeLog(requester, ascc.fromAccManifestId(), LogAction.Modified);
                }
            }
        }

        return updated;
    }

    public List<BccManifestId> updateBccList(ScoreUser requester, List<BccUpdateRequest> requestList) {
        if (requestList == null || requestList.isEmpty()) {
            return Collections.emptyList();
        }

        List<BccManifestId> updatedBccManifestIdList = new ArrayList<>();
        for (BccUpdateRequest request : requestList) {
            if (updateBcc(requester, request)) {
                updatedBccManifestIdList.add(request.bccManifestId());
            }
        }
        return updatedBccManifestIdList;
    }

    public boolean updateBcc(ScoreUser requester, BccUpdateRequest request) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        BccSummaryRecord bcc = query.getBccSummary(request.bccManifestId());
        if (bcc == null) {
            return false;
        }
        AccSummaryRecord acc = query.getAccSummary(bcc.fromAccManifestId());
        if (acc == null) {
            return false;
        }

        if (CcState.WIP != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be updated " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be updated.");
        }

        if (!requester.isAdministrator() && !acc.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        var command = repositoryFactory.accCommandRepository(requester);
        boolean updated = command.update(request.bccManifestId(),
                request.entityType(),
                (request.cardinalityMin() != null || request.cardinalityMax() != null) ?
                        new Cardinality(request.cardinalityMin(), request.cardinalityMax()) : null,
                request.deprecated(),
                request.nillable(),
                valueConstraintOf(request.defaultValue(), request.fixedValue()),
                new Definition(request.definition(), request.definitionSource()));
        if (updated) {
            makeLog(requester, acc.accManifestId(), LogAction.Modified);
        }

        return updated;
    }

    public List<BccpManifestId> updateBccpList(ScoreUser requester, List<BccpUpdateRequest> requestList) {
        if (requestList == null || requestList.isEmpty()) {
            return Collections.emptyList();
        }

        List<BccpManifestId> updatedBccpManifestIdList = new ArrayList<>();
        for (BccpUpdateRequest request : requestList) {
            if (updateBccp(requester, request)) {
                updatedBccpManifestIdList.add(request.bccpManifestId());
            }
        }
        return updatedBccpManifestIdList;
    }

    private boolean updateBccp(ScoreUser requester, BccpUpdateRequest request) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        if (request.bccpManifestId() == null) {
            throw new IllegalArgumentException("The request does not contain a 'bccpManifestId', " +
                    "which is required to identify the BCCP to be updated.");
        }

        var query = repositoryFactory.bccpQueryRepository(requester);
        BccpSummaryRecord bccp = query.getBccpSummary(request.bccpManifestId());
        if (bccp == null) {
            throw new IllegalArgumentException("No BCCP exists for the provided manifest ID: "
                    + request.bccpManifestId() + ". Please ensure the manifest ID is correct.");
        }

        if (CcState.WIP != bccp.state()) {
            throw new IllegalArgumentException("The BCCP '" + bccp.den() + "' cannot be updated " +
                    "because it is in the '" + bccp.state() + "' state. "
                    + "Only BCCPs in the 'WIP' state can be updated.");
        }

        if (!requester.isAdministrator() && !bccp.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("You can't modify this BCCP because you're not the owner. " +
                    "Only the owner of this BCCP (" + bccp.owner().loginId() + ") can make changes.");
        }

        var command = repositoryFactory.bccpCommandRepository(requester);
        boolean updated = command.update(request.bccpManifestId(),
                request.propertyTerm(),
                request.nillable(),
                request.deprecated(),
                request.namespaceId(),
                valueConstraintOf(request.defaultValue(), request.fixedValue()),
                new Definition(request.definition(), request.definitionSource()));
        if (updated) {
            makeLog(requester, bccp.bccpManifestId(), LogAction.Modified);

            if (hasLength(request.propertyTerm()) && compare(bccp.propertyTerm(), request.propertyTerm()) != 0) {
                // propagate DEN changes
                var accQuery = repositoryFactory.accQueryRepository(requester);
                var accCommand = repositoryFactory.accCommandRepository(requester);
                for (BccSummaryRecord bcc : accQuery.getBccSummaryList(bccp.bccpManifestId())) {
                    accCommand.syncDen(bcc.bccManifestId());
                    makeLog(requester, bcc.fromAccManifestId(), LogAction.Modified);
                }
            }
        }

        return updated;
    }

    public List<DtManifestId> updateDtList(ScoreUser requester, List<DtUpdateRequest> requestList) {
        if (requestList == null || requestList.isEmpty()) {
            return Collections.emptyList();
        }

        List<DtManifestId> updatedDtDetailsList = new ArrayList<>();
        for (DtUpdateRequest request : requestList) {
            if (updateDt(requester, request, false)) {
                updatedDtDetailsList.add(request.dtManifestId());
            }
        }
        return updatedDtDetailsList;
    }

    private boolean updateDt(ScoreUser requester, DtUpdateRequest request, boolean skipOwnershipCheck) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        var query = repositoryFactory.dtQueryRepository(requester);
        DtSummaryRecord dt = query.getDtSummary(request.dtManifestId());
        if (dt == null) {
            return false;
        }

        if (CcState.WIP != dt.state()) {
            throw new IllegalArgumentException("The DT '" + dt.den() + "' cannot be updated " +
                    "because it is in the '" + dt.state() + "' state. "
                    + "Only DTs in the 'WIP' state can be updated.");
        }

        if (!skipOwnershipCheck && !requester.isAdministrator() && !dt.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        // Ensure exactly one 'isDefault' = true
        long defaultCount = request.dtAwdPriList().stream()
                .filter(DtAwdPriSummaryRecord::isDefault)
                .count();

        if (defaultCount > 1) {
            throw new IllegalArgumentException("Only one primitive value can be set as default.");
        } else if (defaultCount == 0) {
            throw new IllegalArgumentException("At least one primitive value must be set as default.");
        }

        List<DtAwdPriSummaryRecord> awdPriListBefore = query.getDtAwdPriSummaryList(dt.dtManifestId());

        var command = repositoryFactory.dtCommandRepository(requester);
        boolean updated = command.update(request.dtManifestId(),
                request.qualifier(),
                request.sixDigitId(),
                request.deprecated(),
                request.namespaceId(),
                request.contentComponentDefinition(),
                new Definition(request.definition(), request.definitionSource()));

        // Fetch existing values as a map
        Map<DtAwdPriId, DtAwdPriSummaryRecord> existingValues = awdPriListBefore
                .stream()
                .collect(Collectors.toMap(DtAwdPriSummaryRecord::dtAwdPriId, Function.identity()));

        // Process updates and additions of primitive values
        for (var value : request.dtAwdPriList()) {
            DtAwdPriId valueId = value.dtAwdPriId();
            if (existingValues.containsKey(valueId)) {
                boolean updatedAwdPri = command.updateDtAwdPri(valueId, value.cdtPriName(),
                        value.xbtManifestId(), value.codeListManifestId(), value.agencyIdListManifestId(), value.isDefault());
                if (updatedAwdPri) {
                    updated = true;
                }
                existingValues.remove(valueId);
            } else {
                DtAwdPriId createdId = command.createDtAwdPri(dt.release().releaseId(), dt.dtId(), value.cdtPriName(),
                        value.xbtManifestId(), value.codeListManifestId(), value.agencyIdListManifestId(), value.isDefault());
                if (createdId != null) {
                    updated = true;
                }
            }
        }

        // Remove any remaining (deleted) values
        for (DtAwdPriId valueId : existingValues.keySet()) {
            boolean deleted = command.deleteDtAwdPri(valueId);
            if (deleted) {
                updated = true;
            }
        }

        if (updated) {
            makeLog(requester, dt.dtManifestId(), LogAction.Modified);

            propagateToInheritedDts(requester, query, dt, awdPriListBefore);
        }

        return updated;
    }

    /**
     * Passes what the save changed on a Data Type on to the Data Types that are based on it. A Data Type that is not in WIP
     * state cannot be edited. If the change reaches only what it can still decide itself (Namespace, Deprecated, the
     * definitions), it is skipped together with the Data Types below it. If the change reaches its value domains, the save is
     * refused, because the derived Data Type would otherwise not follow its base.
     */
    private void propagateToInheritedDts(ScoreUser requester, DtQueryRepository query,
                                         DtSummaryRecord before, List<DtAwdPriSummaryRecord> awdPriListBefore) {

        DtSummaryRecord after = query.getDtSummary(before.dtManifestId());
        List<DtAwdPriSummaryRecord> awdPriListAfter = query.getDtAwdPriSummaryList(before.dtManifestId());

        DtDerivedChanges.ListIdentity lists = listIdentity(requester);
        for (DtSummaryRecord inheritedDt : query.getInheritedDtSummaryList(before.dtManifestId())) {
            List<DtAwdPriSummaryRecord> inheritedPris = query.getDtAwdPriSummaryList(inheritedDt.dtManifestId());
            if (CcState.WIP != inheritedDt.state()) {
                List<String> blocking = DtDerivedChanges.blockingForDt(awdPriListBefore, awdPriListAfter, inheritedPris, lists);
                if (!blocking.isEmpty()) {
                    throw new IllegalArgumentException("The DT '" + before.den() + "' cannot be saved because the change of its "
                            + String.join(", ", blocking) + " must be passed on to the DT '" + inheritedDt.den()
                            + "', which is in the '" + inheritedDt.state() + "' state. Only DTs in the 'WIP' state can be updated.");
                }
                logger.info("The change of the DT '{}' was not passed on to the DT '{}' (and the DTs below it) " +
                        "because it is in the '{}' state and the change does not reach what it must follow.",
                        before.den(), inheritedDt.den(), inheritedDt.state());
                continue;
            }

            DtDerivedChanges.forDt(before, awdPriListBefore, after, awdPriListAfter, inheritedDt, inheritedPris, lists)
                    .ifPresent(inheritedRequest -> updateDt(requester, inheritedRequest, true));
        }
    }

    /** Tells the Code Lists and the Agency ID Lists of value domains apart by their GUIDs, which a list has in every release. */
    private DtDerivedChanges.ListIdentity listIdentity(ScoreUser requester) {
        Map<CodeListManifestId, Object> codeLists = new HashMap<>();
        Map<AgencyIdListManifestId, Object> agencyIdLists = new HashMap<>();
        return new DtDerivedChanges.ListIdentity(
                id -> codeLists.computeIfAbsent(id, key ->
                        repositoryFactory.codeListQueryRepository(requester).getCodeListSummary(key).guid()),
                id -> agencyIdLists.computeIfAbsent(id, key ->
                        repositoryFactory.agencyIdListQueryRepository(requester).getAgencyIdListSummary(key).guid()));
    }

    /** See {@link #propagateToInheritedDts}; the owner Data Type of a supplementary component is the one that must be in WIP state. */
    private void propagateToInheritedDtScs(ScoreUser requester, DtQueryRepository query,
                                           DtScSummaryRecord before, List<DtScAwdPriSummaryRecord> awdPriListBefore) {

        DtScSummaryRecord after = query.getDtScSummary(before.dtScManifestId());
        List<DtScAwdPriSummaryRecord> awdPriListAfter = query.getDtScAwdPriSummaryList(before.dtScManifestId());

        DtDerivedChanges.ListIdentity lists = listIdentity(requester);
        for (DtScSummaryRecord inheritedDtSc : query.getInheritedDtScSummaryList(before.dtScManifestId())) {
            List<DtScAwdPriSummaryRecord> inheritedPris = query.getDtScAwdPriSummaryList(inheritedDtSc.dtScManifestId());
            DtSummaryRecord ownerDt = query.getDtSummary(inheritedDtSc.ownerDtManifestId());
            if (ownerDt != null && CcState.WIP != ownerDt.state()) {
                List<String> blocking = DtDerivedChanges.blockingForDtSc(
                        before, awdPriListBefore, after, awdPriListAfter, inheritedDtSc, inheritedPris, lists);
                if (!blocking.isEmpty()) {
                    throw new IllegalArgumentException("The supplementary component '" + before.den() + "' cannot be saved because "
                            + "the change of its " + String.join(", ", blocking) + " must be passed on to '" + inheritedDtSc.den()
                            + "' of the DT '" + ownerDt.den() + "', which is in the '" + ownerDt.state()
                            + "' state. Only DTs in the 'WIP' state can be updated.");
                }
                logger.info("The change of the supplementary component '{}' was not passed on to '{}' of the DT '{}' " +
                        "(and the DTs below it) because that DT is in the '{}' state and the change does not reach what it must follow.",
                        before.den(), inheritedDtSc.den(), ownerDt.den(), ownerDt.state());
                continue;
            }

            DtDerivedChanges.forDtSc(before, awdPriListBefore, after, awdPriListAfter, inheritedDtSc, inheritedPris, lists)
                    .ifPresent(inheritedRequest -> updateDtSc(requester, inheritedRequest, true));
        }
    }

    public List<DtScManifestId> updateDtScList(ScoreUser requester, List<DtScUpdateRequest> requestList) {
        if (requestList == null || requestList.isEmpty()) {
            return Collections.emptyList();
        }

        List<DtScManifestId> updatedDtScManifestIdList = new ArrayList<>();
        for (DtScUpdateRequest request : requestList) {
            if (updateDtSc(requester, request, false)) {
                updatedDtScManifestIdList.add(request.dtScManifestId());
            }
        }
        return updatedDtScManifestIdList;
    }

    private boolean updateDtSc(ScoreUser requester, DtScUpdateRequest request, boolean skipOwnershipCheck) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (request == null) {
            throw new IllegalArgumentException("'request' must not be null.");
        }

        var query = repositoryFactory.dtQueryRepository(requester);

        DtScSummaryRecord dtSc = query.getDtScSummary(request.dtScManifestId());
        if (dtSc == null) {
            return false;
        }

        DtSummaryRecord dt = query.getDtSummary(dtSc.ownerDtManifestId());
        if (dt == null) {
            return false;
        }

        if (CcState.WIP != dt.state()) {
            throw new IllegalArgumentException("The DT '" + dt.den() + "' cannot be updated " +
                    "because it is in the '" + dt.state() + "' state. "
                    + "Only DTs in the 'WIP' state can be updated.");
        }

        if (!skipOwnershipCheck && !requester.isAdministrator() && !dt.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        // Ensure exactly one 'isDefault' = true
        long defaultCount = request.dtScAwdPriList().stream()
                .filter(DtScAwdPriSummaryRecord::isDefault)
                .count();

        if (defaultCount > 1) {
            throw new IllegalArgumentException("Only one primitive value can be set as default.");
        } else if (defaultCount == 0) {
            throw new IllegalArgumentException("At least one primitive value must be set as default.");
        }

        // Issue #1240
        // Only a Property Term that is given to the component is checked. Several components of a Data Type may already
        // share one (List. Identifier and List. Name of a Code based Data Type), and editing something else of them,
        // such as the Definition, must not be refused for it. The DEN check below catches an identical component.
        if (!Objects.equals(request.propertyTerm(), dtSc.propertyTerm())) {
            ensureUniquenessOfPropertyTerm(requester, dtSc, request.propertyTerm());
        }

        ensureUniquenessOfDen(requester, dtSc,
                dtSc.objectClassTerm(),
                request.propertyTerm(),
                request.representationTerm());

        List<DtScAwdPriSummaryRecord> awdPriListBefore = query.getDtScAwdPriSummaryList(dtSc.dtScManifestId());

        var command = repositoryFactory.dtCommandRepository(requester);
        boolean updated = command.updateDtSc(request.dtScManifestId(),
                request.propertyTerm(),
                request.representationTerm(),
                (request.cardinalityMin() != null || request.cardinalityMax() != null) ?
                        new Cardinality(request.cardinalityMin(), request.cardinalityMax()) : null,
                request.deprecated(),
                hasLength(request.fixedValue()) ?
                        new ValueConstraint(null, request.fixedValue()) :
                        (hasLength(request.defaultValue()) ? new ValueConstraint(request.defaultValue(), null) : null),
                new Definition(request.definition(), request.definitionSource()));


        // Fetch existing values as a map
        Map<DtScAwdPriId, DtScAwdPriSummaryRecord> existingValues = awdPriListBefore
                .stream()
                .collect(Collectors.toMap(DtScAwdPriSummaryRecord::dtScAwdPriId, Function.identity()));

        // Process updates and additions of primitive values
        for (var value : request.dtScAwdPriList()) {
            DtScAwdPriId valueId = value.dtScAwdPriId();
            if (existingValues.containsKey(valueId)) {
                boolean updatedScAwdPri = command.updateDtScAwdPri(valueId, value.cdtPriName(),
                        value.xbtManifestId(), value.codeListManifestId(), value.agencyIdListManifestId(), value.isDefault());
                if (updatedScAwdPri) {
                    updated = true;
                }
                existingValues.remove(valueId);
            } else {
                DtScAwdPriId createdId = command.createDtScAwdPri(dt.release().releaseId(), dtSc.dtScId(), value.cdtPriName(),
                        value.xbtManifestId(), value.codeListManifestId(), value.agencyIdListManifestId(), value.isDefault());
                if (createdId != null) {
                    updated = true;
                }
            }
        }

        // Remove any remaining (deleted) values
        for (DtScAwdPriId valueId : existingValues.keySet()) {
            boolean deleted = command.deleteDtScAwdPri(valueId);
            if (deleted) {
                updated = true;
            }
        }

        if (updated) {
            makeLog(requester, dt.dtManifestId(), LogAction.Modified);

            propagateToInheritedDtScs(requester, query, dtSc, awdPriListBefore);
        }

        return updated;
    }

    private void ensureUniquenessOfPropertyTerm(ScoreUser requester, DtScSummaryRecord dtSc, String propertyTerm) {
        if (repositoryFactory.dtQueryRepository(requester)
                .hasSamePropertyTerm(dtSc.dtScManifestId(), propertyTerm)) {
            throw new IllegalArgumentException("There is an another supplementary component whose property term is same with the request: " + propertyTerm);
        }
    }

    private void ensureUniquenessOfDen(ScoreUser requester, DtScSummaryRecord dtSc,
                                       String objectClassTerm,
                                       String propertyTerm,
                                       String representationTerm) {
        var dtQuery = repositoryFactory.dtQueryRepository(requester);
        if (dtQuery.hasSameDen(dtSc.dtScManifestId(), objectClassTerm, propertyTerm, representationTerm)) {
            String den = DenUtils.dtScUniquenessDen(objectClassTerm, propertyTerm, representationTerm);
            throw new IllegalArgumentException("There is an another supplementary component whose DEN is same with the request: " + den);
        }

        if (dtSc.basedDtScManifestId() != null) {
            DtScSummaryRecord basedDtSc = dtQuery.getDtScSummary(dtSc.basedDtScManifestId());
            ensureUniquenessOfDen(requester, basedDtSc, objectClassTerm, propertyTerm, representationTerm);
        }
    }

    public boolean updateBasedAccManifestId(
            ScoreUser requester, AccManifestId accManifestId, AccManifestId basedAccManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (accManifestId == null) {
            throw new IllegalArgumentException("'accManifestId' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        AccSummaryRecord acc = query.getAccSummary(accManifestId);

        if (CcState.WIP != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be updated " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be updated.");
        }

        if (!requester.isAdministrator() && !acc.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }
        if (basedAccManifestId != null) {
            AccSummaryRecord basedAcc = query.getAccSummary(basedAccManifestId);
            if (basedAcc == null) {
                throw new IllegalArgumentException("Base ACC does not exist.");
            }
            assertReferencedReleaseAllowed(
                    requester,
                    acc.release(),
                    basedAcc.release(),
                    "The base ACC",
                    "the target ACC",
                    "a base ACC");
            assertNoCircularBase(query, acc, basedAcc);
        }

        var command = repositoryFactory.accCommandRepository(requester);
        boolean updated = command.updateBasedAccManifestId(accManifestId, basedAccManifestId);
        if (updated) {
            makeLog(requester, accManifestId, LogAction.Modified);
        }
        return updated;
    }

    /**
     * Rejects a base ACC that is the ACC itself or that already inherits from the ACC,
     * because the base chain would then become circular.
     */
    private void assertNoCircularBase(AccQueryRepository query, AccSummaryRecord acc, AccSummaryRecord basedAcc) {
        Set<AccManifestId> visited = new HashSet<>();
        AccSummaryRecord cur = basedAcc;
        while (cur != null && visited.add(cur.accManifestId())) {
            if (acc.accManifestId().equals(cur.accManifestId())) {
                throw new IllegalArgumentException("The ACC '" + basedAcc.den() + "' cannot be the base of the ACC '"
                        + acc.den() + "' because it would create a circular inheritance.");
            }
            cur = (cur.basedAccManifestId() != null) ? query.getAccSummary(cur.basedAccManifestId()) : null;
        }
    }

    public boolean updateState(ScoreUser requester, AccManifestId accManifestId, CcState state) {
        return updateState(requester, accManifestId, state, null, null);
    }

    public boolean updateState(ScoreUser requester, AccManifestId accManifestId, CcState state, String comment) {
        return updateState(requester, accManifestId, state, comment, null);
    }

    public boolean updateState(ScoreUser requester, AccManifestId accManifestId, CcState state, String comment,
                               String projectFieldOptionOverride) {
        return updateState(requester, accManifestId, state, comment, projectFieldOptionOverride, false);
    }

    /**
     * {@code releaseProcess} is for the release process only: it moves the components of a release to and from
     * ReleaseDraft and to Published, whoever owns them. The endpoint-facing overloads leave those moves out.
     */
    public boolean updateState(ScoreUser requester, AccManifestId accManifestId, CcState state, String comment,
                               String projectFieldOptionOverride, boolean releaseProcess) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (accManifestId == null) {
            throw new IllegalArgumentException("'accManifestId' must not be null.");
        }

        if (state == null) {
            throw new IllegalArgumentException("'state' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        AccSummaryRecord acc = query.getAccSummary(accManifestId);

        CcState prevState = acc.state();
        CcState nextState = state;

        if (!prevState.canMove(nextState)) {
            throw new IllegalArgumentException("The core component in '" + prevState + "' state cannot move to '" + nextState + "' state.");
        }

        if (!releaseProcess) {
            assertEndpointMove(requester, prevState, nextState);
        }

        boolean restore = prevState == CcState.Deleted && nextState == CcState.WIP;
        if (restore) {
            assertSameRoleAsOwner(requester, acc.owner(), "restore");
        } else {
            if (!requester.isAdministrator() && !acc.owner().userId().equals(requester.userId()) && !(releaseProcess && prevState.isImplicitMove(nextState))) {
                throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
            }

            if (nextState != CcState.Deleted && acc.namespaceId() == null) {
                throw new IllegalArgumentException("'" + acc.den() + "' namespace required.");
            }
        }

        boolean updated = repositoryFactory.accCommandRepository(requester).updateState(accManifestId, state);
        if (updated) {
            makeLog(requester, accManifestId,
                    (nextState == CcState.Deleted) ? LogAction.Deleted :
                            (restore ? LogAction.Restored : LogAction.Modified));
            stateChangeEventPublisher.publish(
                    CcType.ACC, accManifestId, prevState, nextState, requester.userId(), comment, projectFieldOptionOverride);
        }

        return updated;
    }

    public boolean updateAsccpRoleOfAcc(ScoreUser requester, AsccpManifestId asccpManifestId, AccManifestId roleOfAccManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (asccpManifestId == null) {
            throw new IllegalArgumentException("'asccpManifestId' must not be null.");
        }

        if (roleOfAccManifestId == null) {
            throw new IllegalArgumentException("'roleOfAccManifestId' must not be null.");
        }

        var query = repositoryFactory.asccpQueryRepository(requester);
        AsccpSummaryRecord asccp = query.getAsccpSummary(asccpManifestId);

        CcState state = asccp.state();
        if (CcState.WIP != state) {
            throw new IllegalArgumentException("The ASCCP '" + asccp.den() + "' cannot be updated " +
                    "because it is in the '" + asccp.state() + "' state. "
                    + "Only ASCCPs in the 'WIP' state can be updated.");
        }

        if (!requester.isAdministrator() && !asccp.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }
        AccSummaryRecord roleOfAcc = repositoryFactory.accQueryRepository(requester).getAccSummary(roleOfAccManifestId);
        if (roleOfAcc == null) {
            throw new IllegalArgumentException("Role ACC does not exist.");
        }
        assertReferencedReleaseAllowed(
                requester,
                asccp.release(),
                roleOfAcc.release(),
                "The role ACC",
                "the target ASCCP",
                "a role ACC");

        boolean updated = repositoryFactory.asccpCommandRepository(requester).updateRoleOfAcc(asccpManifestId, roleOfAccManifestId);
        if (updated) {
            var accCommand = repositoryFactory.accCommandRepository(requester);
            for (AsccSummaryRecord ascc : repositoryFactory.accQueryRepository(requester).getAsccSummaryList(asccpManifestId)) {
                accCommand.syncDen(ascc.asccManifestId());
            }
            makeLog(requester, asccpManifestId, LogAction.Modified);
        }

        return updated;
    }

    public boolean updateState(ScoreUser requester, AsccpManifestId asccpManifestId, CcState state) {
        return updateState(requester, asccpManifestId, state, null, null);
    }

    public boolean updateState(ScoreUser requester, AsccpManifestId asccpManifestId, CcState state, String comment) {
        return updateState(requester, asccpManifestId, state, comment, null);
    }

    public boolean updateState(ScoreUser requester, AsccpManifestId asccpManifestId, CcState state, String comment,
                               String projectFieldOptionOverride) {
        return updateState(requester, asccpManifestId, state, comment, projectFieldOptionOverride, false);
    }

    /**
     * {@code releaseProcess} is for the release process only: it moves the components of a release to and from
     * ReleaseDraft and to Published, whoever owns them. The endpoint-facing overloads leave those moves out.
     */
    public boolean updateState(ScoreUser requester, AsccpManifestId asccpManifestId, CcState state, String comment,
                               String projectFieldOptionOverride, boolean releaseProcess) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (asccpManifestId == null) {
            throw new IllegalArgumentException("'asccpManifestId' must not be null.");
        }

        if (state == null) {
            throw new IllegalArgumentException("'state' must not be null.");
        }

        var query = repositoryFactory.asccpQueryRepository(requester);
        AsccpSummaryRecord asccp = query.getAsccpSummary(asccpManifestId);

        CcState prevState = asccp.state();
        CcState nextState = state;

        if (!prevState.canMove(nextState)) {
            throw new IllegalArgumentException("The core component in '" + prevState + "' state cannot move to '" + nextState + "' state.");
        }

        if (!releaseProcess) {
            assertEndpointMove(requester, prevState, nextState);
        }

        boolean restore = prevState == CcState.Deleted && nextState == CcState.WIP;
        if (restore) {
            assertSameRoleAsOwner(requester, asccp.owner(), "restore");
        } else {
            if (!requester.isAdministrator() && !asccp.owner().userId().equals(requester.userId()) && !(releaseProcess && prevState.isImplicitMove(nextState))) {
                throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
            }

            if (nextState != CcState.Deleted && asccp.namespaceId() == null) {
                throw new IllegalArgumentException("'" + asccp.den() + "' namespace required.");
            }
        }

        boolean updated = repositoryFactory.asccpCommandRepository(requester).updateState(asccpManifestId, state);
        if (updated) {
            makeLog(requester, asccpManifestId,
                    (nextState == CcState.Deleted) ? LogAction.Deleted :
                            (restore ? LogAction.Restored : LogAction.Modified));
            stateChangeEventPublisher.publish(
                    CcType.ASCCP, asccpManifestId, prevState, nextState, requester.userId(), comment, projectFieldOptionOverride);
        }

        return updated;
    }

    /** The data type of a BCCP is a BDT: one that is based on another data type, which a CDT is not. */
    private static void assertIsBdt(DtSummaryRecord dt) {
        if (dt.basedDtManifestId() == null) {
            throw new IllegalArgumentException("A BCCP cannot use a CDT as its data type; choose a BDT.");
        }
    }

    public boolean updateBccpDt(ScoreUser requester, BccpManifestId bccpManifestId, DtManifestId dtManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (bccpManifestId == null) {
            throw new IllegalArgumentException("'bccpManifestId' must not be null.");
        }

        if (dtManifestId == null) {
            throw new IllegalArgumentException("'dtManifestId' must not be null.");
        }

        var query = repositoryFactory.bccpQueryRepository(requester);
        BccpSummaryRecord bccp = query.getBccpSummary(bccpManifestId);

        CcState state = bccp.state();
        if (CcState.WIP != state) {
            throw new IllegalArgumentException("Only the core component in 'WIP' state can be modified.");
        }

        if (!requester.isAdministrator() && !bccp.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }
        DtSummaryRecord bdt = repositoryFactory.dtQueryRepository(requester).getDtSummary(dtManifestId);
        if (bdt == null) {
            throw new IllegalArgumentException("Target BDT does not exist.");
        }
        assertReferencedReleaseAllowed(
                requester,
                bccp.release(),
                bdt.release(),
                "The target BDT",
                "the target BCCP",
                "a BDT");
        assertIsBdt(bdt);

        boolean updated = repositoryFactory.bccpCommandRepository(requester).updateDt(bccpManifestId, dtManifestId);
        if (updated) {
            var accCommand = repositoryFactory.accCommandRepository(requester);
            for (BccSummaryRecord bcc : repositoryFactory.accQueryRepository(requester).getBccSummaryList(bccpManifestId)) {
                accCommand.syncDen(bcc.bccManifestId());
            }
            makeLog(requester, bccpManifestId, LogAction.Modified);
        }

        return updated;
    }

    public boolean updateState(ScoreUser requester, BccpManifestId bccpManifestId, CcState state) {
        return updateState(requester, bccpManifestId, state, null, null);
    }

    public boolean updateState(ScoreUser requester, BccpManifestId bccpManifestId, CcState state, String comment) {
        return updateState(requester, bccpManifestId, state, comment, null);
    }

    public boolean updateState(ScoreUser requester, BccpManifestId bccpManifestId, CcState state, String comment,
                               String projectFieldOptionOverride) {
        return updateState(requester, bccpManifestId, state, comment, projectFieldOptionOverride, false);
    }

    /**
     * {@code releaseProcess} is for the release process only: it moves the components of a release to and from
     * ReleaseDraft and to Published, whoever owns them. The endpoint-facing overloads leave those moves out.
     */
    public boolean updateState(ScoreUser requester, BccpManifestId bccpManifestId, CcState state, String comment,
                               String projectFieldOptionOverride, boolean releaseProcess) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (bccpManifestId == null) {
            throw new IllegalArgumentException("'bccpManifestId' must not be null.");
        }

        if (state == null) {
            throw new IllegalArgumentException("'state not be null.");
        }

        var query = repositoryFactory.bccpQueryRepository(requester);
        BccpSummaryRecord bccp = query.getBccpSummary(bccpManifestId);

        CcState prevState = bccp.state();
        CcState nextState = state;

        if (!prevState.canMove(nextState)) {
            throw new IllegalArgumentException("The core component in '" + prevState + "' state cannot move to '" + nextState + "' state.");
        }

        if (!releaseProcess) {
            assertEndpointMove(requester, prevState, nextState);
        }

        boolean restore = prevState == CcState.Deleted && nextState == CcState.WIP;
        if (restore) {
            assertSameRoleAsOwner(requester, bccp.owner(), "restore");
        } else {
            if (!requester.isAdministrator() && !bccp.owner().userId().equals(requester.userId()) && !(releaseProcess && prevState.isImplicitMove(nextState))) {
                throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
            }

            if (nextState != CcState.Deleted && bccp.namespaceId() == null) {
                throw new IllegalArgumentException("'" + bccp.den() + "' namespace required.");
            }
        }

        boolean updated = repositoryFactory.bccpCommandRepository(requester).updateState(bccpManifestId, state);
        if (updated) {
            makeLog(requester, bccpManifestId,
                    (nextState == CcState.Deleted) ? LogAction.Deleted :
                            (restore ? LogAction.Restored : LogAction.Modified));
            stateChangeEventPublisher.publish(
                    CcType.BCCP, bccpManifestId, prevState, nextState, requester.userId(), comment, projectFieldOptionOverride);
        }

        return updated;
    }

    public boolean updateState(ScoreUser requester, DtManifestId dtManifestId, CcState state) {
        return updateState(requester, dtManifestId, state, null, null);
    }

    public boolean updateState(ScoreUser requester, DtManifestId dtManifestId, CcState state, String comment) {
        return updateState(requester, dtManifestId, state, comment, null);
    }

    public boolean updateState(ScoreUser requester, DtManifestId dtManifestId, CcState state, String comment,
                               String projectFieldOptionOverride) {
        return updateState(requester, dtManifestId, state, comment, projectFieldOptionOverride, false);
    }

    /**
     * {@code releaseProcess} is for the release process only: it moves the components of a release to and from
     * ReleaseDraft and to Published, whoever owns them. The endpoint-facing overloads leave those moves out.
     */
    public boolean updateState(ScoreUser requester, DtManifestId dtManifestId, CcState state, String comment,
                               String projectFieldOptionOverride, boolean releaseProcess) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (dtManifestId == null) {
            throw new IllegalArgumentException("'dtManifestId' must not be null.");
        }

        if (state == null) {
            throw new IllegalArgumentException("'state not be null.");
        }

        var query = repositoryFactory.dtQueryRepository(requester);
        DtSummaryRecord dt = query.getDtSummary(dtManifestId);

        CcState prevState = dt.state();
        CcState nextState = state;

        if (!prevState.canMove(nextState)) {
            throw new IllegalArgumentException("The core component in '" + prevState + "' state cannot move to '" + nextState + "' state.");
        }

        if (!releaseProcess) {
            assertEndpointMove(requester, prevState, nextState);
        }

        boolean restore = prevState == CcState.Deleted && nextState == CcState.WIP;
        if (restore) {
            assertSameRoleAsOwner(requester, dt.owner(), "restore");
        } else {
            if (!requester.isAdministrator() && !dt.owner().userId().equals(requester.userId()) && !(releaseProcess && prevState.isImplicitMove(nextState))) {
                throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
            }

            if (nextState != CcState.Deleted && dt.namespaceId() == null) {
                throw new IllegalArgumentException("'" + dt.den() + "' namespace required.");
            }
        }

        boolean updated = repositoryFactory.dtCommandRepository(requester).updateState(dtManifestId, state);
        if (updated) {
            makeLog(requester, dtManifestId,
                    (nextState == CcState.Deleted) ? LogAction.Deleted :
                            (restore ? LogAction.Restored : LogAction.Modified));
            stateChangeEventPublisher.publish(
                    CcType.DT, dtManifestId, prevState, nextState, requester.userId(), comment, projectFieldOptionOverride);
        }

        return updated;
    }

    /**
     * Purges the given components together. Components that reference one another (an ASCCP and the ACC
     * it is the role of, an ACC and the BCCP of its BCCs) can only be purged in a dependency order that
     * is not known up front, so the ones that cannot be purged yet are retried as long as a round purges
     * something. What remains is reported, with the reason of each, instead of being skipped silently.
     *
     * @throws IllegalArgumentException if a component could not be purged; the request is one transaction, so
     *                                  nothing is purged then.
     */
    public void purge(ScoreUser requester,
                      Collection<AccManifestId> accManifestIdList,
                      Collection<AsccpManifestId> asccpManifestIdList,
                      Collection<BccpManifestId> bccpManifestIdList,
                      Collection<DtManifestId> dtManifestIdList) {

        record Purge(String label, Runnable action) {
        }

        List<Purge> pending = new ArrayList<>();
        if (asccpManifestIdList != null) {
            asccpManifestIdList.forEach(id -> pending.add(new Purge("ASCCP " + id, () -> purge(requester, id))));
        }
        if (accManifestIdList != null) {
            accManifestIdList.forEach(id -> pending.add(new Purge("ACC " + id, () -> purge(requester, id))));
        }
        if (bccpManifestIdList != null) {
            bccpManifestIdList.forEach(id -> pending.add(new Purge("BCCP " + id, () -> purge(requester, id))));
        }
        if (dtManifestIdList != null) {
            dtManifestIdList.forEach(id -> pending.add(new Purge("DT " + id, () -> purge(requester, id))));
        }

        Map<String, String> failures = new LinkedHashMap<>();
        boolean purged = true;
        while (purged && !pending.isEmpty()) {
            purged = false;
            failures.clear();
            for (Iterator<Purge> iterator = pending.iterator(); iterator.hasNext(); ) {
                Purge purge = iterator.next();
                try {
                    purge.action().run();
                    iterator.remove();
                    purged = true;
                } catch (RuntimeException e) {
                    failures.put(purge.label(), e.getMessage());
                }
            }
        }

        if (!pending.isEmpty()) {
            throw new IllegalArgumentException("Could not purge " + failures.size() + " component(s): " +
                    failures.entrySet().stream()
                            .map(e -> e.getKey() + " (" + e.getValue() + ")")
                            .collect(Collectors.joining("; ")));
        }
    }

    /**
     * The moves an endpoint may ask for. ReleaseDraft is reached, left and turned into Published by the release
     * process only, and Draft and Candidate belong to developers as QA and Production belong to end-users.
     */
    private void assertEndpointMove(ScoreUser requester, CcState prevState, CcState nextState) {
        if (prevState.isImplicitMove(nextState)) {
            throw new IllegalArgumentException("The core component in '" + prevState + "' state can move to '" +
                    nextState + "' state only by the release process.");
        }
        if ((nextState == CcState.Draft || nextState == CcState.Candidate) && !requester.isDeveloper()) {
            throw new IllegalArgumentException("Only developers can move the core component to '" + nextState + "' state.");
        }
        if ((nextState == CcState.QA || nextState == CcState.Production) && requester.isDeveloper()) {
            throw new IllegalArgumentException("Only end-users can move the core component to '" + nextState + "' state.");
        }
    }

    /**
     * A Deleted core component can be restored or purged only by a user in the same role as its owner, as a
     * Code List and an Agency ID List can.
     */
    private void assertSameRoleAsOwner(ScoreUser requester, UserSummaryRecord owner, String action) {
        if (owner.isDeveloper() != requester.isDeveloper()) {
            if (owner.isDeveloper()) {
                throw new IllegalArgumentException("Only developers can " + action + " this component.");
            } else {
                throw new IllegalArgumentException("Only end-users can " + action + " this component.");
            }
        }
    }

    public boolean purge(ScoreUser requester, AccManifestId accManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (accManifestId == null) {
            throw new IllegalArgumentException("'accManifestId' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        AccSummaryRecord acc = query.getAccSummary(accManifestId);
        assertSameRoleAsOwner(requester, acc.owner(), "purge");
        if (acc.componentType() == UserExtensionGroup) {
            var asccpQuery = repositoryFactory.asccpQueryRepository(requester);
            AsccpSummaryRecord groupAsccp = asccpQuery.getAsccpSummaryList(accManifestId).stream().findFirst().orElse(null);

            var accQuery = repositoryFactory.accQueryRepository(requester);
            AsccSummaryRecord ascc = accQuery.getAsccSummaryList(groupAsccp.asccpManifestId()).stream().findFirst().orElse(null);

            discard(sessionService.getScoreSystemUser(), ascc.asccManifestId(), true, Modified, LogUtils.generateHash());
            purge(sessionService.getScoreSystemUser(), groupAsccp.asccpManifestId(), true);
        }

        if (CcState.Deleted != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be purged " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'Deleted' state can be purged.");
        }

        if (!repositoryFactory.asccpQueryRepository(requester)
                .getAsccpSummaryList(accManifestId)
                .isEmpty()) {
            throw new IllegalArgumentException("Please purge related-ASCCPs first before purging the ACC '" + acc.den() + "'.");
        }

        if (!query.getInheritedAccSummaryList(accManifestId).isEmpty()) {
            throw new IllegalArgumentException("Please purge derivations first before purging the ACC '" + acc.den() + "'.");
        }

        return repositoryFactory.accCommandRepository(requester).delete(accManifestId);
    }

    public boolean purge(ScoreUser requester, AsccpManifestId asccpManifestId) {
        return purge(requester, asccpManifestId, false);
    }

    public boolean purge(ScoreUser requester, AsccpManifestId asccpManifestId, boolean skipStateCheck) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (asccpManifestId == null) {
            throw new IllegalArgumentException("'asccpManifestId' must not be null.");
        }

        var query = repositoryFactory.asccpQueryRepository(requester);
        AsccpSummaryRecord asccp = query.getAsccpSummary(asccpManifestId);

        if (!skipStateCheck) {
            assertSameRoleAsOwner(requester, asccp.owner(), "purge");
        }
        if (!skipStateCheck && CcState.Deleted != asccp.state()) {
            throw new IllegalArgumentException("The ASCCP '" + asccp.den() + "' cannot be purged " +
                    "because it is in the '" + asccp.state() + "' state. "
                    + "Only ASCCPs in the 'Deleted' state can be purged.");
        }

        if (!repositoryFactory.accQueryRepository(requester)
                .getAsccSummaryList(asccpManifestId)
                .isEmpty()) {
            throw new IllegalArgumentException("Please purge related-ASCCs first before purging the ASCCP '" + asccp.den() + "'.");
        }

        return repositoryFactory.asccpCommandRepository(requester).delete(asccpManifestId);
    }

    public boolean purge(ScoreUser requester, BccpManifestId bccpManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (bccpManifestId == null) {
            throw new IllegalArgumentException("'bccpManifestId' must not be null.");
        }

        var query = repositoryFactory.bccpQueryRepository(requester);
        BccpSummaryRecord bccp = query.getBccpSummary(bccpManifestId);
        assertSameRoleAsOwner(requester, bccp.owner(), "purge");

        if (CcState.Deleted != bccp.state()) {
            throw new IllegalArgumentException("The BCCP '" + bccp.den() + "' cannot be purged " +
                    "because it is in the '" + bccp.state() + "' state. "
                    + "Only BCCPs in the 'Deleted' state can be purged.");
        }

        if (!repositoryFactory.accQueryRepository(requester)
                .getBccSummaryList(bccpManifestId)
                .isEmpty()) {
            throw new IllegalArgumentException("Please purge related-BCCs first before purging the BCCP '" + bccp.den() + "'.");
        }

        return repositoryFactory.bccpCommandRepository(requester).delete(bccpManifestId);
    }

    public boolean purge(ScoreUser requester, DtManifestId dtManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (dtManifestId == null) {
            throw new IllegalArgumentException("'dtManifestId' must not be null.");
        }

        var query = repositoryFactory.dtQueryRepository(requester);
        DtSummaryRecord dt = query.getDtSummary(dtManifestId);
        assertSameRoleAsOwner(requester, dt.owner(), "purge");

        if (CcState.Deleted != dt.state()) {
            throw new IllegalArgumentException("The DT '" + dt.den() + "' cannot be purged " +
                    "because it is in the '" + dt.state() + "' state. "
                    + "Only DTs in the 'Deleted' state can be purged.");
        }

        if (!query.getInheritedDtSummaryList(dtManifestId).isEmpty()) {
            throw new IllegalArgumentException("Please purge derivations first before purging the DT '" + dt.den() + "'.");
        }

        if (!repositoryFactory.bccpQueryRepository(requester).getBccpSummaryList(dtManifestId).isEmpty()) {
            throw new IllegalArgumentException("Please purge related-BCCPs first before purging the DT '" + dt.den() + "'.");
        }

        return repositoryFactory.dtCommandRepository(requester).delete(dtManifestId);
    }

    public boolean discard(ScoreUser requester, AsccManifestId asccManifestId) {
        return discard(requester, asccManifestId, false, Modified, LogUtils.generateHash());
    }

    public boolean discard(ScoreUser requester, AsccManifestId asccManifestId, boolean skipStateCheck,
                           LogAction logAction, String logHash) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (asccManifestId == null) {
            throw new IllegalArgumentException("'asccManifestId' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        AsccSummaryRecord ascc = query.getAsccSummary(asccManifestId);
        if (ascc == null) {
            return false;
        }

        AccSummaryRecord acc = query.getAccSummary(ascc.fromAccManifestId());
        if (acc == null) {
            return false;
        }

        if (!skipStateCheck && CcState.WIP != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be deleted " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be deleted.");
        }

        if (!requester.isAdministrator() && !acc.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        int bieUsageCount = repositoryFactory.topLevelAsbiepQueryRepository(requester).countReferences(ascc.asccManifestId());
        if (bieUsageCount > 0) {
            throw new IllegalArgumentException("This association is referenced in " + bieUsageCount + " BIE(s) and cannot be deleted.");
        }

        var command = repositoryFactory.accCommandRepository(requester);
        boolean updated = command.delete(asccManifestId);
        if (updated) {
            makeLog(requester, acc.accManifestId(), logAction, logHash);
        }

        return updated;
    }

    public boolean discard(ScoreUser requester, BccManifestId bccManifestId) {
        return discard(requester, bccManifestId, false, Modified, LogUtils.generateHash());
    }

    public boolean discard(ScoreUser requester, BccManifestId bccManifestId, boolean skipStateCheck,
                           LogAction logAction, String logHash) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (bccManifestId == null) {
            throw new IllegalArgumentException("'bccManifestId' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        BccSummaryRecord bcc = query.getBccSummary(bccManifestId);
        if (bcc == null) {
            return false;
        }

        AccSummaryRecord acc = query.getAccSummary(bcc.fromAccManifestId());
        if (acc == null) {
            return false;
        }

        if (!skipStateCheck && CcState.WIP != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be deleted " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be deleted.");
        }

        if (!requester.isAdministrator() && !acc.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        int bieUsageCount = repositoryFactory.topLevelAsbiepQueryRepository(requester).countReferences(bcc.bccManifestId());
        if (bieUsageCount > 0) {
            throw new IllegalArgumentException("This association is referenced in " + bieUsageCount + " BIE(s) and cannot be deleted.");
        }

        var command = repositoryFactory.accCommandRepository(requester);
        boolean updated = command.delete(bccManifestId);
        if (updated) {
            makeLog(requester, acc.accManifestId(), logAction, logHash);
        }

        return updated;
    }

    public void updateAccSequence(ScoreUser requester, AccManifestId accManifestId,
                                  AsccpOrBccpManifestId item, @Nullable AsccpOrBccpManifestId after) {

        if (requester == null) {
            throw new IllegalArgumentException("`requester` must not be null.");
        }

        if (accManifestId == null) {
            throw new IllegalArgumentException("`accManifestId` must not be null.");
        }

        if (item == null) {
            throw new IllegalArgumentException("`item` must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        AccSummaryRecord acc = query.getAccSummary(accManifestId);
        if (acc == null) {
            return;
        }

        if (CcState.WIP != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be updated " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be updated.");
        }

        if (!requester.isAdministrator() && !acc.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        repositoryFactory.seqKeyCommandRepository(requester).move(accManifestId, item, after);
        makeLog(requester, acc.accManifestId(), LogAction.Modified);
    }

    public void reviseAcc(ScoreUser requester, AccManifestId accManifestId) {
        reviseAcc(requester, accManifestId, false);
    }

    public void reviseAcc(ScoreUser requester, AccManifestId accManifestId, boolean recreateLog) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (accManifestId == null) {
            throw new IllegalArgumentException("'accManifestId' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        AccSummaryRecord prevAcc = query.getAccSummary(accManifestId);

        if (requester.isDeveloper()) {
            if (CcState.Published != prevAcc.state()) {
                throw new IllegalArgumentException("Only the core component in 'Published' state can be revised.");
            }
        } else {
            if (CcState.Production != prevAcc.state()) {
                throw new IllegalArgumentException("Only the core component in 'Production' state can be revised.");
            }
        }

        ReleaseSummaryRecord workingRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(prevAcc.release().libraryId(), "Working");

        ReleaseId targetReleaseId = prevAcc.release().releaseId();
        if (requester.isDeveloper()) {
            if (!targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to revise the component in 'Working' branch for developers.");
            }
        } else {
            if (targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to revise the component in non-'Working' branch for end-users.");
            }
        }

        boolean ownerIsDeveloper = prevAcc.owner().isDeveloper();

        if (requester.isDeveloper() != ownerIsDeveloper) {
            throw new IllegalArgumentException("It only allows to revise the component for users in the same roles.");
        }

        // a revision goes on from the log the component is in now
        if (repositoryFactory.accQueryRepository(requester).getAccDetails(accManifestId).log() == null) {
            if (!recreateLog) {
                throw new LogNotFoundException("The history (log) of this ACC cannot be found.");
            }
            makeLog(requester, accManifestId, LogAction.Added);
        }

        repositoryFactory.accCommandRepository(requester).revise(accManifestId);
        makeLog(requester, accManifestId, LogAction.Revised);
        // Revising creates a new WIP revision from the released state — publish it so the GitHub
        // project fieldOption sync moves the linked issue back into the in-progress fieldOption (issue #1533).
        stateChangeEventPublisher.publish(
                CcType.ACC, accManifestId, prevAcc.state(), CcState.WIP, requester.userId());
    }

    public void cancelAcc(ScoreUser requester, AccManifestId accManifestId, String comment, String projectFieldOptionOverride) {
        cancelAcc(requester, accManifestId, comment, projectFieldOptionOverride, false);
    }

    public void cancelAcc(ScoreUser requester, AccManifestId accManifestId, String comment, String projectFieldOptionOverride,
                          boolean recreateLog) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (accManifestId == null) {
            throw new IllegalArgumentException("'accManifestId' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        AccSummaryRecord prevAcc = query.getAccSummary(accManifestId);

        if (CcState.WIP != prevAcc.state()) {
            throw new IllegalArgumentException("The ACC '" + prevAcc.den() + "' cannot be cancelled " +
                    "because it is in the '" + prevAcc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be cancelled.");
        }

        ReleaseSummaryRecord workingRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(prevAcc.release().libraryId(), "Working");

        ReleaseId targetReleaseId = prevAcc.release().releaseId();
        if (requester.isDeveloper()) {
            if (!targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to cancel the component in 'Working' branch for developers.");
            }
        } else {
            if (targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to cancel the component in non-'Working' branch for end-users.");
            }
        }

        boolean ownerIsDeveloper = prevAcc.owner().isDeveloper();

        if (requester.isDeveloper() != ownerIsDeveloper) {
            throw new IllegalArgumentException("It only allows to cancel the component for users in the same roles.");
        }

        repositoryFactory.accCommandRepository(requester).cancel(accManifestId, recreateLog);

        // Cancelling reverts WIP to the previously released revision. Publish it like an explicit state
        // change so any linked GitHub issues get the user-edited status comment (issue #1533 follow-up).
        CcState revertedTo = requester.isDeveloper() ? CcState.Published : CcState.Production;
        stateChangeEventPublisher.publish(
                CcType.ACC, accManifestId, CcState.WIP, revertedTo, requester.userId(), comment, projectFieldOptionOverride);
    }

    public void reviseAsccp(ScoreUser requester, AsccpManifestId asccpManifestId) {
        reviseAsccp(requester, asccpManifestId, false);
    }

    public void reviseAsccp(ScoreUser requester, AsccpManifestId asccpManifestId, boolean recreateLog) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (asccpManifestId == null) {
            throw new IllegalArgumentException("'asccpManifestId' must not be null.");
        }

        var query = repositoryFactory.asccpQueryRepository(requester);
        AsccpSummaryRecord prevAsccp = query.getAsccpSummary(asccpManifestId);

        if (requester.isDeveloper()) {
            if (CcState.Published != prevAsccp.state()) {
                throw new IllegalArgumentException("Only the core component in 'Published' state can be revised.");
            }
        } else {
            if (CcState.Production != prevAsccp.state()) {
                throw new IllegalArgumentException("Only the core component in 'Production' state can be revised.");
            }
        }

        ReleaseSummaryRecord workingRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(prevAsccp.release().libraryId(), "Working");

        ReleaseId targetReleaseId = prevAsccp.release().releaseId();
        if (requester.isDeveloper()) {
            if (!targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to revise the component in 'Working' branch for developers.");
            }
        } else {
            if (targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to revise the component in non-'Working' branch for end-users.");
            }
        }

        boolean ownerIsDeveloper = prevAsccp.owner().isDeveloper();

        if (requester.isDeveloper() != ownerIsDeveloper) {
            throw new IllegalArgumentException("It only allows to revise the component for users in the same roles.");
        }

        // a revision goes on from the log the component is in now
        if (repositoryFactory.asccpQueryRepository(requester).getAsccpDetails(asccpManifestId).log() == null) {
            if (!recreateLog) {
                throw new LogNotFoundException("The history (log) of this ASCCP cannot be found.");
            }
            makeLog(requester, asccpManifestId, LogAction.Added);
        }

        repositoryFactory.asccpCommandRepository(requester).revise(asccpManifestId);
        makeLog(requester, asccpManifestId, LogAction.Revised);
        // Publish the revise (released -> WIP) so the GitHub project fieldOption sync moves the linked issue
        // back into the in-progress fieldOption (issue #1533).
        stateChangeEventPublisher.publish(
                CcType.ASCCP, asccpManifestId, prevAsccp.state(), CcState.WIP, requester.userId());
    }

    public void cancelAsccp(ScoreUser requester, AsccpManifestId asccpManifestId, String comment, String projectFieldOptionOverride) {
        cancelAsccp(requester, asccpManifestId, comment, projectFieldOptionOverride, false);
    }

    public void cancelAsccp(ScoreUser requester, AsccpManifestId asccpManifestId, String comment, String projectFieldOptionOverride,
                            boolean recreateLog) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (asccpManifestId == null) {
            throw new IllegalArgumentException("'asccpManifestId' must not be null.");
        }

        var query = repositoryFactory.asccpQueryRepository(requester);
        AsccpSummaryRecord prevAsccp = query.getAsccpSummary(asccpManifestId);

        if (CcState.WIP != prevAsccp.state()) {
            throw new IllegalArgumentException("The ASCCP '" + prevAsccp.den() + "' cannot be cancelled " +
                    "because it is in the '" + prevAsccp.state() + "' state. "
                    + "Only ASCCPs in the 'WIP' state can be cancelled.");
        }

        ReleaseSummaryRecord workingRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(prevAsccp.release().libraryId(), "Working");

        ReleaseId targetReleaseId = prevAsccp.release().releaseId();
        if (requester.isDeveloper()) {
            if (!targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to cancel the component in 'Working' branch for developers.");
            }
        } else {
            if (targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to cancel the component in non-'Working' branch for end-users.");
            }
        }

        boolean ownerIsDeveloper = prevAsccp.owner().isDeveloper();

        if (requester.isDeveloper() != ownerIsDeveloper) {
            throw new IllegalArgumentException("It only allows to cancel the component for users in the same roles.");
        }

        repositoryFactory.asccpCommandRepository(requester).cancel(asccpManifestId, recreateLog);

        CcState revertedTo = requester.isDeveloper() ? CcState.Published : CcState.Production;
        stateChangeEventPublisher.publish(
                CcType.ASCCP, asccpManifestId, CcState.WIP, revertedTo, requester.userId(), comment, projectFieldOptionOverride);
    }

    public void reviseBccp(ScoreUser requester, BccpManifestId bccpManifestId) {
        reviseBccp(requester, bccpManifestId, false);
    }

    public void reviseBccp(ScoreUser requester, BccpManifestId bccpManifestId, boolean recreateLog) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (bccpManifestId == null) {
            throw new IllegalArgumentException("'bccpManifestId' must not be null.");
        }

        var query = repositoryFactory.bccpQueryRepository(requester);
        BccpSummaryRecord prevBccp = query.getBccpSummary(bccpManifestId);

        if (requester.isDeveloper()) {
            if (CcState.Published != prevBccp.state()) {
                throw new IllegalArgumentException("Only the core component in 'Published' state can be revised.");
            }
        } else {
            if (CcState.Production != prevBccp.state()) {
                throw new IllegalArgumentException("Only the core component in 'Production' state can be revised.");
            }
        }

        ReleaseSummaryRecord workingRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(prevBccp.release().libraryId(), "Working");

        ReleaseId targetReleaseId = prevBccp.release().releaseId();
        if (requester.isDeveloper()) {
            if (!targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to revise the component in 'Working' branch for developers.");
            }
        } else {
            if (targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to revise the component in non-'Working' branch for end-users.");
            }
        }

        boolean ownerIsDeveloper = prevBccp.owner().isDeveloper();

        if (requester.isDeveloper() != ownerIsDeveloper) {
            throw new IllegalArgumentException("It only allows to revise the component for users in the same roles.");
        }

        // a revision goes on from the log the component is in now
        if (repositoryFactory.bccpQueryRepository(requester).getBccpDetails(bccpManifestId).log() == null) {
            if (!recreateLog) {
                throw new LogNotFoundException("The history (log) of this BCCP cannot be found.");
            }
            makeLog(requester, bccpManifestId, LogAction.Added);
        }

        repositoryFactory.bccpCommandRepository(requester).revise(bccpManifestId);
        makeLog(requester, bccpManifestId, LogAction.Revised);
        // Publish the revise (released -> WIP) so the GitHub project fieldOption sync moves the linked issue
        // back into the in-progress fieldOption (issue #1533).
        stateChangeEventPublisher.publish(
                CcType.BCCP, bccpManifestId, prevBccp.state(), CcState.WIP, requester.userId());
    }

    public void cancelBccp(ScoreUser requester, BccpManifestId bccpManifestId, String comment, String projectFieldOptionOverride) {
        cancelBccp(requester, bccpManifestId, comment, projectFieldOptionOverride, false);
    }

    public void cancelBccp(ScoreUser requester, BccpManifestId bccpManifestId, String comment, String projectFieldOptionOverride,
                           boolean recreateLog) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (bccpManifestId == null) {
            throw new IllegalArgumentException("'bccpManifestId' must not be null.");
        }

        var query = repositoryFactory.bccpQueryRepository(requester);
        BccpSummaryRecord prevBccp = query.getBccpSummary(bccpManifestId);

        if (CcState.WIP != prevBccp.state()) {
            throw new IllegalArgumentException("The BCCP '" + prevBccp.den() + "' cannot be cancelled " +
                    "because it is in the '" + prevBccp.state() + "' state. "
                    + "Only BCCPs in the 'WIP' state can be cancelled.");
        }

        ReleaseSummaryRecord workingRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(prevBccp.release().libraryId(), "Working");

        ReleaseId targetReleaseId = prevBccp.release().releaseId();
        if (requester.isDeveloper()) {
            if (!targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to cancel the component in 'Working' branch for developers.");
            }
        } else {
            if (targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to cancel the component in non-'Working' branch for end-users.");
            }
        }

        boolean ownerIsDeveloper = prevBccp.owner().isDeveloper();

        if (requester.isDeveloper() != ownerIsDeveloper) {
            throw new IllegalArgumentException("It only allows to cancel the component for users in the same roles.");
        }

        repositoryFactory.bccpCommandRepository(requester).cancel(bccpManifestId, recreateLog);

        CcState revertedTo = requester.isDeveloper() ? CcState.Published : CcState.Production;
        stateChangeEventPublisher.publish(
                CcType.BCCP, bccpManifestId, CcState.WIP, revertedTo, requester.userId(), comment, projectFieldOptionOverride);
    }

    public void reviseDt(ScoreUser requester, DtManifestId dtManifestId) {
        reviseDt(requester, dtManifestId, false);
    }

    public void reviseDt(ScoreUser requester, DtManifestId dtManifestId, boolean recreateLog) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (dtManifestId == null) {
            throw new IllegalArgumentException("'dtManifestId' must not be null.");
        }

        var query = repositoryFactory.dtQueryRepository(requester);
        DtSummaryRecord prevDt = query.getDtSummary(dtManifestId);

        if (requester.isDeveloper()) {
            if (CcState.Published != prevDt.state()) {
                throw new IllegalArgumentException("Only the core component in 'Published' state can be revised.");
            }
        } else {
            if (CcState.Production != prevDt.state()) {
                throw new IllegalArgumentException("Only the core component in 'Production' state can be revised.");
            }
        }

        ReleaseSummaryRecord workingRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(prevDt.release().libraryId(), "Working");

        ReleaseId targetReleaseId = prevDt.release().releaseId();
        if (requester.isDeveloper()) {
            if (!targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to revise the component in 'Working' branch for developers.");
            }
        } else {
            if (targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to revise the component in non-'Working' branch for end-users.");
            }
        }

        boolean ownerIsDeveloper = prevDt.owner().isDeveloper();

        if (requester.isDeveloper() != ownerIsDeveloper) {
            throw new IllegalArgumentException("It only allows to revise the component for users in the same roles.");
        }

        // a revision goes on from the log the component is in now
        if (repositoryFactory.dtQueryRepository(requester).getDtDetails(dtManifestId).log() == null) {
            if (!recreateLog) {
                throw new LogNotFoundException("The history (log) of this DT cannot be found.");
            }
            makeLog(requester, dtManifestId, LogAction.Added);
        }

        repositoryFactory.dtCommandRepository(requester).revise(dtManifestId);
        makeLog(requester, dtManifestId, LogAction.Revised);
        // Publish the revise (released -> WIP) so the GitHub project fieldOption sync moves the linked issue
        // back into the in-progress fieldOption (issue #1533).
        stateChangeEventPublisher.publish(
                CcType.DT, dtManifestId, prevDt.state(), CcState.WIP, requester.userId());
    }

    public void cancelDt(ScoreUser requester, DtManifestId dtManifestId, String comment, String projectFieldOptionOverride) {
        cancelDt(requester, dtManifestId, comment, projectFieldOptionOverride, false);
    }

    public void cancelDt(ScoreUser requester, DtManifestId dtManifestId, String comment, String projectFieldOptionOverride,
                         boolean recreateLog) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (dtManifestId == null) {
            throw new IllegalArgumentException("'dtManifestId' must not be null.");
        }

        var query = repositoryFactory.dtQueryRepository(requester);
        DtSummaryRecord prevDt = query.getDtSummary(dtManifestId);

        if (CcState.WIP != prevDt.state()) {
            throw new IllegalArgumentException("The DT '" + prevDt.den() + "' cannot be cancelled " +
                    "because it is in the '" + prevDt.state() + "' state. "
                    + "Only DTs in the 'WIP' state can be cancelled.");
        }

        ReleaseSummaryRecord workingRelease = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(prevDt.release().libraryId(), "Working");

        ReleaseId targetReleaseId = prevDt.release().releaseId();
        if (requester.isDeveloper()) {
            if (!targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to cancel the component in 'Working' branch for developers.");
            }
        } else {
            if (targetReleaseId.equals(workingRelease.releaseId())) {
                throw new IllegalArgumentException("It only allows to cancel the component in non-'Working' branch for end-users.");
            }
        }

        boolean ownerIsDeveloper = prevDt.owner().isDeveloper();

        if (requester.isDeveloper() != ownerIsDeveloper) {
            throw new IllegalArgumentException("It only allows to cancel the component for users in the same roles.");
        }

        repositoryFactory.dtCommandRepository(requester).cancel(dtManifestId, recreateLog);

        CcState revertedTo = requester.isDeveloper() ? CcState.Published : CcState.Production;
        stateChangeEventPublisher.publish(
                CcType.DT, dtManifestId, CcState.WIP, revertedTo, requester.userId(), comment, projectFieldOptionOverride);
    }

    public void transferOwnership(
            ScoreUser requester, ScoreUser targetUser, AccManifestId accManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (targetUser == null) {
            throw new IllegalArgumentException("'targetUser' must not be null.");
        }

        if (accManifestId == null) {
            throw new IllegalArgumentException("'accManifestId' must not be null.");
        }

        var query = repositoryFactory.accQueryRepository(requester);
        AccSummaryRecord acc = query.getAccSummary(accManifestId);
        if (acc == null) {
            throw new IllegalStateException("ACC not found.");
        }

        if (CcState.WIP != acc.state()) {
            throw new IllegalArgumentException("The ACC '" + acc.den() + "' cannot be transferred " +
                    "because it is in the '" + acc.state() + "' state. "
                    + "Only ACCs in the 'WIP' state can be transferred.");
        }

        if (!requester.isAdministrator() && !acc.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        var command = repositoryFactory.accCommandRepository(requester);

        // Perform ownership transfer
        boolean success = command.updateOwnership(targetUser, accManifestId);

        if (!success) {
            throw new AccessDeniedException("Ownership transfer failed due to insufficient permissions.");
        }

        makeLog(requester, accManifestId, Modified);
    }

    public void transferOwnership(
            ScoreUser requester, ScoreUser targetUser, AsccpManifestId asccpManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (targetUser == null) {
            throw new IllegalArgumentException("'targetUser' must not be null.");
        }

        if (asccpManifestId == null) {
            throw new IllegalArgumentException("'asccpManifestId' must not be null.");
        }

        var query = repositoryFactory.asccpQueryRepository(requester);
        AsccpSummaryRecord asccp = query.getAsccpSummary(asccpManifestId);
        if (asccp == null) {
            throw new IllegalStateException("ASCCP not found.");
        }

        if (CcState.WIP != asccp.state()) {
            throw new IllegalArgumentException("The ASCCP '" + asccp.den() + "' cannot be transferred " +
                    "because it is in the '" + asccp.state() + "' state. "
                    + "Only ASCCPs in the 'WIP' state can be transferred.");
        }

        if (!requester.isAdministrator() && !asccp.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        var command = repositoryFactory.asccpCommandRepository(requester);

        // Perform ownership transfer
        boolean success = command.updateOwnership(targetUser, asccpManifestId);

        if (!success) {
            throw new AccessDeniedException("Ownership transfer failed due to insufficient permissions.");
        }

        makeLog(requester, asccpManifestId, Modified);
    }

    public void transferOwnership(
            ScoreUser requester, ScoreUser targetUser, BccpManifestId bccpManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (targetUser == null) {
            throw new IllegalArgumentException("'targetUser' must not be null.");
        }

        if (bccpManifestId == null) {
            throw new IllegalArgumentException("'bccpManifestId' must not be null.");
        }

        var query = repositoryFactory.bccpQueryRepository(requester);
        BccpSummaryRecord bccp = query.getBccpSummary(bccpManifestId);
        if (bccp == null) {
            throw new IllegalStateException("BCCP not found.");
        }

        if (CcState.WIP != bccp.state()) {
            throw new IllegalArgumentException("The BCCP '" + bccp.den() + "' cannot be transferred " +
                    "because it is in the '" + bccp.state() + "' state. "
                    + "Only BCCPs in the 'WIP' state can be transferred.");
        }

        if (!requester.isAdministrator() && !bccp.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        var command = repositoryFactory.bccpCommandRepository(requester);

        // Perform ownership transfer
        boolean success = command.updateOwnership(targetUser, bccpManifestId);

        if (!success) {
            throw new AccessDeniedException("Ownership transfer failed due to insufficient permissions.");
        }

        makeLog(requester, bccpManifestId, Modified);
    }

    public void transferOwnership(
            ScoreUser requester, ScoreUser targetUser, DtManifestId dtManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (targetUser == null) {
            throw new IllegalArgumentException("'targetUser' must not be null.");
        }

        if (dtManifestId == null) {
            throw new IllegalArgumentException("'dtManifestId' must not be null.");
        }

        var query = repositoryFactory.dtQueryRepository(requester);
        DtSummaryRecord dt = query.getDtSummary(dtManifestId);
        if (dt == null) {
            throw new IllegalStateException("DT not found.");
        }

        if (CcState.WIP != dt.state()) {
            throw new IllegalArgumentException("The DT '" + dt.den() + "' cannot be transferred " +
                    "because it is in the '" + dt.state() + "' state. "
                    + "Only DTs in the 'WIP' state can be transferred.");
        }

        if (!requester.isAdministrator() && !dt.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        var command = repositoryFactory.dtCommandRepository(requester);

        // Perform ownership transfer
        boolean success = command.updateOwnership(targetUser, dtManifestId);

        if (!success) {
            throw new AccessDeniedException("Ownership transfer failed due to insufficient permissions.");
        }

        makeLog(requester, dtManifestId, Modified);
    }

    public boolean discard(ScoreUser requester, DtScManifestId dtScManifestId, boolean skipOwnershipCheck) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (dtScManifestId == null) {
            throw new IllegalArgumentException("'dtScManifestId' must not be null.");
        }

        var query = repositoryFactory.dtQueryRepository(requester);
        DtScSummaryRecord dtSc = query.getDtScSummary(dtScManifestId);
        if (dtSc == null) {
            throw new IllegalArgumentException("DT_SC record not found.");
        }

        DtSummaryRecord dt = query.getDtSummary(dtSc.ownerDtManifestId());
        if (dt == null) {
            throw new IllegalArgumentException("DT record not found.");
        }

        if (CcState.WIP != dt.state()) {
            throw new IllegalArgumentException("The DT_SC '" + dtSc.propertyTerm() + "' cannot be deleted " +
                    "because it is in the '" + dt.state() + "' state. "
                    + "Only DT_SCs in the 'WIP' state can be deleted.");
        }

        if (!skipOwnershipCheck && !requester.isAdministrator() && !dt.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        int bieUsageCount = repositoryFactory.topLevelAsbiepQueryRepository(requester).countReferences(dtScManifestId);
        if (bieUsageCount > 0) {
            throw new IllegalArgumentException("This association is referenced in " + bieUsageCount + " BIE(s) and cannot be deleted.");
        }

        for (DtScSummaryRecord inheritedDtSc : query.getInheritedDtScSummaryList(dtScManifestId)) {
            discard(requester, inheritedDtSc.dtScManifestId(), true);
        }

        var command = repositoryFactory.dtCommandRepository(requester);
        boolean updated = command.delete(dtScManifestId);
        if (updated) {
            makeLog(requester, dt.dtManifestId(), LogAction.Modified);
        }

        return updated;
    }

    public DtScManifestId createDtSc(ScoreUser requester, DtManifestId ownerDtManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (ownerDtManifestId == null) {
            throw new IllegalArgumentException("'ownerDtManifestId' must not be null.");
        }

        var query = repositoryFactory.dtQueryRepository(requester);

        DtSummaryRecord dt = query.getDtSummary(ownerDtManifestId);
        if (dt == null) {
            throw new IllegalArgumentException("DT record not found.");
        }

        if (CcState.WIP != dt.state()) {
            throw new IllegalArgumentException(buildDtScStateErrorMessage(dt));
        }

        if (!requester.isAdministrator() && !dt.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }

        List<DtSummaryRecord> blockingDerivedDts = findNonWipInheritedDts(query, ownerDtManifestId);
        if (!blockingDerivedDts.isEmpty()) {
            throw new IllegalArgumentException(buildDtScDerivedStateErrorMessage(dt, blockingDerivedDts));
        }

        var command = repositoryFactory.dtCommandRepository(requester);
        DtScManifestId dtScManifestId = command.appendDtSc(ownerDtManifestId);
        makeLog(requester, ownerDtManifestId, Modified);

        for (DtSummaryRecord inheritedDt : query.getInheritedDtSummaryList(ownerDtManifestId)) {
            createDtScFromBase(requester, inheritedDt.dtManifestId(), dtScManifestId);
        }

        return dtScManifestId;
    }

    public DtScManifestId createDtScFromBase(ScoreUser requester, DtManifestId ownerDtManifestId, DtScManifestId basedDtScManifestId) {

        if (requester == null) {
            throw new IllegalArgumentException("'requester' must not be null.");
        }

        if (ownerDtManifestId == null) {
            throw new IllegalArgumentException("'ownerDtManifestId' must not be null.");
        }

        var query = repositoryFactory.dtQueryRepository(requester);

        DtSummaryRecord dt = query.getDtSummary(ownerDtManifestId);
        if (dt == null) {
            throw new IllegalArgumentException("DT record not found.");
        }

        if (CcState.WIP != dt.state()) {
            throw new IllegalArgumentException(buildDtScStateErrorMessage(dt));
        }

        List<DtSummaryRecord> blockingDerivedDts = findNonWipInheritedDts(query, ownerDtManifestId);
        if (!blockingDerivedDts.isEmpty()) {
            throw new IllegalArgumentException(buildDtScDerivedStateErrorMessage(dt, blockingDerivedDts));
        }

        var command = repositoryFactory.dtCommandRepository(requester);
        DtScManifestId dtScManifestId = command.createDtScFromBase(ownerDtManifestId, basedDtScManifestId);
        makeLog(requester, ownerDtManifestId, Modified);

        for (DtSummaryRecord inheritedDt : query.getInheritedDtSummaryList(ownerDtManifestId)) {
            createDtScFromBase(requester, inheritedDt.dtManifestId(), dtScManifestId);
        }

        return dtScManifestId;
    }

    private List<DtSummaryRecord> findNonWipInheritedDts(DtQueryRepository query, DtManifestId dtManifestId) {
        List<DtSummaryRecord> nonWipInheritedDts = new ArrayList<>();
        collectNonWipInheritedDts(query, dtManifestId, nonWipInheritedDts, new HashSet<>());
        return nonWipInheritedDts;
    }

    private void collectNonWipInheritedDts(DtQueryRepository query, DtManifestId dtManifestId,
                                           List<DtSummaryRecord> nonWipInheritedDts,
                                           Set<DtManifestId> visitedDtManifestIds) {
        if (dtManifestId == null || !visitedDtManifestIds.add(dtManifestId)) {
            return;
        }

        for (DtSummaryRecord inheritedDt : query.getInheritedDtSummaryList(dtManifestId)) {
            if (CcState.WIP != inheritedDt.state()) {
                nonWipInheritedDts.add(inheritedDt);
            }
            collectNonWipInheritedDts(query, inheritedDt.dtManifestId(), nonWipInheritedDts, visitedDtManifestIds);
        }
    }

    private String buildDtScStateErrorMessage(DtSummaryRecord dt) {
        return "The supplementary component cannot be added to DT '" + dt.den() + "' because it is in the '"
                + dt.state() + "' state. Supplementary components can only be added to DTs in the 'WIP' state.";
    }

    private String buildDtScDerivedStateErrorMessage(DtSummaryRecord dt, List<DtSummaryRecord> blockingDerivedDts) {
        String blockedDerivedDts = blockingDerivedDts.stream()
                .map(blockingDt -> "'" + blockingDt.den() + "' (" + blockingDt.state() + ")")
                .collect(Collectors.joining(", "));
        String subject = (blockingDerivedDts.size() == 1) ? "the following derived DT is" : "the following derived DTs are";
        return "The supplementary component cannot be added to DT '" + dt.den() + "' because " + subject
                + " not in the 'WIP' state: " + blockedDerivedDts + ". "
                + "Supplementary components can only be added when the target DT and all derived DTs are in the 'WIP' state.";
    }

    public void discardCoreComponents(ScoreUser requester, Collection<ReleaseId> releaseIdSet) {
        // TODO
    }

    public AccManifestId appendUserExtension(
            ScoreUser requester, AccSummaryRecord eAcc, AccSummaryRecord ueAcc, ReleaseId releaseId) {
        if (requester.isDeveloper()) {
            throw new IllegalArgumentException("Developer cannot create User Extension.");
        }

        if (ueAcc != null) {
            if (ueAcc.state() == CcState.Production) {
                reviseAcc(requester, ueAcc.accManifestId());
            }
            return ueAcc.accManifestId();
        } else {
            return createNewUserExtensionGroupACC(requester, eAcc, releaseId);
        }
    }

    private AccManifestId createNewUserExtensionGroupACC(ScoreUser requester, AccSummaryRecord eAcc, ReleaseId releaseId) {
        String objectClassTerm = Utility.getUserExtensionGroupObjectClassTerm(eAcc.objectClassTerm());

        AccManifestId ueAccManifestId = createAcc(requester, new AccCreateRequest(
                releaseId, null,
                objectClassTerm, OagisComponentType.UserExtensionGroup, AccType.Extension,
                "A system created component containing user extension to the " + eAcc.objectClassTerm() + ".",
                null, null));

        AsccpManifestId ueAsccpManifestId = createAsccp(requester, new AsccpCreateRequest(
                releaseId, ueAccManifestId,
                objectClassTerm, AsccpType.Default, false,
                CcState.Production, null,
                new Definition("A system created component containing user extension to the " + eAcc.objectClassTerm() + ".", null),
                null));

        // The base ACC is a published component of another user, so this internal append bypasses the
        // WIP/owner guard of the endpoint-facing overload.
        createAscc(requester, AsccCreateRequest.builder(eAcc.accManifestId(), ueAsccpManifestId)
                .cardinalityMin(1)
                .cardinalityMax(1)
                .build(), LogAction.Modified, LogUtils.generateHash(), false);

        return ueAccManifestId;
    }

    public AsccManifestId refactorAscc(ScoreUser requester, AsccManifestId asccManifestId, AccManifestId accManifestId) {

        assertAccRefactorDestination(requester, accManifestId);

        var accQuery = repositoryFactory.accQueryRepository(requester);
        AsccSummaryRecord targetAscc = accQuery.getAsccSummary(asccManifestId);

        List<AsccSummaryRecord> targetAsccList = accQuery.getRefactorTargetAsccManifestList(asccManifestId, accManifestId);

        String hash = LogUtils.generateHash();

        for (AsccSummaryRecord ascc : targetAsccList) {
            discard(requester, ascc.asccManifestId(), false, LogAction.Refactored, hash);
        }

        return createAscc(requester, new AsccCreateRequest(
                accManifestId,
                targetAscc.toAsccpManifestId(),
                -1,
                targetAscc.cardinality()), LogAction.Refactored, hash, false);
    }

    public BccManifestId refactorBcc(ScoreUser requester, BccManifestId bccManifestId, AccManifestId accManifestId) {

        assertAccRefactorDestination(requester, accManifestId);

        var accQuery = repositoryFactory.accQueryRepository(requester);
        BccSummaryRecord targetBcc = accQuery.getBccSummary(bccManifestId);

        List<BccSummaryRecord> targetBccList = accQuery.getRefactorTargetBccManifestList(bccManifestId, accManifestId);

        String hash = LogUtils.generateHash();

        for (BccSummaryRecord bcc : targetBccList) {
            discard(requester, bcc.bccManifestId(), false, LogAction.Refactored, hash);
        }

        return createBcc(requester, new BccCreateRequest(
                accManifestId,
                targetBcc.toBccpManifestId(),
                -1,
                targetBcc.cardinality()), LogAction.Refactored, hash, false);
    }

    public void ungroup(ScoreUser requester, AccManifestId accManifestId, AsccManifestId asccManifestId) {

        var accQuery = repositoryFactory.accQueryRepository(requester);
        AccSummaryRecord acc = accQuery.getAccSummary(accManifestId);
        if (acc == null) {
            throw new IllegalArgumentException("'accManifestId' parameter must not be null.");
        }

        AsccSummaryRecord ascc = accQuery.getAsccSummary(asccManifestId);
        if (ascc == null) {
            throw new IllegalArgumentException("'asccManifestId' parameter must not be null.");
        }

        var asccpQuery = repositoryFactory.asccpQueryRepository(requester);
        AsccpSummaryRecord toAsccp = asccpQuery.getAsccpSummary(ascc.toAsccpManifestId());
        AccSummaryRecord roleOfAcc = accQuery.getAccSummary(toAsccp.roleOfAccManifestId());

        Stack<AccSummaryRecord> accManifestRecordStack = new Stack();
        accManifestRecordStack.add(roleOfAcc);

        while (roleOfAcc.basedAccManifestId() != null) {
            roleOfAcc = accQuery.getAccSummary(roleOfAcc.basedAccManifestId());
            accManifestRecordStack.add(roleOfAcc);
        }

        String logHash = LogUtils.generateHash();

        var accCommand = repositoryFactory.accCommandRepository(requester);

        // Record the group association's position in the sequence before discarding it,
        // so the ungrouped properties take its exact place.
        int pos = positionOf(accQuery.getAssociationSummaryList(accManifestId), asccManifestId);

        // The group association goes first: while it exists it is a reference to every non-reusable ASCCP
        // below the group, and appending those to this ACC would be refused.
        discard(requester, asccManifestId, false, LogAction.Ungrouped, logHash);

        while (!accManifestRecordStack.isEmpty()) {
            roleOfAcc = accManifestRecordStack.pop();

            CoreComponentGraphContext coreComponentGraphContext =
                    graphContextRepository.buildGraphContext(requester, roleOfAcc.release().releaseId());
            List<Node> children = coreComponentGraphContext.findChildren(
                    coreComponentGraphContext.toNode(roleOfAcc), true);

            for (Node child : children) {
                if (child.getType() == Node.NodeType.ASCC) {
                    AsccSummaryRecord asccChild = accQuery.getAsccSummary((AsccManifestId) child.getManifestId());

                    AsccManifestId movedAsccManifestId = createAscc(requester,
                            AsccCreateRequest.builder(accManifestId, asccChild.toAsccpManifestId())
                                    .pos(pos).build(), LogAction.IGNORE, logHash, true);
                    accCommand.update(movedAsccManifestId,
                            asccChild.cardinality(), asccChild.deprecated(), asccChild.definition());
                } else if (child.getType() == Node.NodeType.BCC) {
                    BccSummaryRecord bccChild = accQuery.getBccSummary((BccManifestId) child.getManifestId());

                    BccManifestId movedBccManifestId = createBcc(requester,
                            BccCreateRequest.builder(accManifestId, bccChild.toBccpManifestId())
                                    .pos(pos).build(), LogAction.IGNORE, logHash, true);
                    if (bccChild.entityType() == EntityType.Attribute) {
                        // This resets the cardinality, so it comes before the other settings.
                        accCommand.update(movedBccManifestId,
                                EntityType.Attribute, null, null, null, null, null);
                    }
                    accCommand.update(movedBccManifestId, null,
                            bccChild.cardinality(), bccChild.deprecated(), bccChild.nillable(),
                            bccChild.valueConstraint(), bccChild.definition());
                }

                // -1 appends every property at the end, which already keeps their order.
                if (pos >= 0) {
                    pos++;
                }
            }
        }
    }

    private static int positionOf(List<CcAssociation> associations, AsccManifestId asccManifestId) {
        for (int index = 0; index < associations.size(); index++) {
            if (associations.get(index) instanceof AsccSummaryRecord ascc && asccManifestId.equals(ascc.asccManifestId())) {
                return index;
            }
        }
        return -1;
    }
}
