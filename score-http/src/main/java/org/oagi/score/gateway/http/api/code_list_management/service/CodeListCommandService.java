package org.oagi.score.gateway.http.api.code_list_management.service;

import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.CcType;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentStateChangeEventPublisher;
import org.oagi.score.gateway.http.api.bie_management.model.CodeListBieReferenceRecord;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.code_list_management.controller.payload.CodeListUpliftingResponse;
import org.oagi.score.gateway.http.api.code_list_management.controller.payload.CreateCodeListRequest;
import org.oagi.score.gateway.http.api.code_list_management.controller.payload.UpdateCodeListRequest;
import org.oagi.score.gateway.http.api.code_list_management.model.*;
import org.oagi.score.gateway.http.api.code_list_management.repository.CodeListCommandRepository;
import org.oagi.score.gateway.http.api.code_list_management.repository.CodeListQueryRepository;
import org.oagi.score.gateway.http.api.log_management.model.LogAction;
import org.oagi.score.gateway.http.api.log_management.model.LogId;
import org.oagi.score.gateway.http.api.log_management.model.LogNotFoundException;
import org.oagi.score.gateway.http.api.log_management.repository.LogCommandRepository;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.util.Pair;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.oagi.score.gateway.http.api.cc_management.model.CcState.*;
import static org.oagi.score.gateway.http.api.cc_management.model.CcState.Deleted;
import static org.oagi.score.gateway.http.api.log_management.model.LogAction.*;
import static org.springframework.util.StringUtils.hasLength;
import static org.springframework.util.StringUtils.hasText;

@Service
@Transactional
public class CodeListCommandService {

    @Autowired
    private RepositoryFactory repositoryFactory;

    @Autowired
    private ComponentStateChangeEventPublisher stateChangeEventPublisher;

    private CodeListCommandRepository command(ScoreUser requester) {
        return repositoryFactory.codeListCommandRepository(requester);
    }

    private CodeListQueryRepository query(ScoreUser requester) {
        return repositoryFactory.codeListQueryRepository(requester);
    }

    private LogCommandRepository logCommand(ScoreUser requester) {
        return repositoryFactory.logCommandRepository(requester);
    }

    public CodeListManifestId create(ScoreUser requester, CreateCodeListRequest request) {

        var command = command(requester);

        // A developer makes a code list in the Working release, and an end user in another release.
        boolean working = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(request.releaseId()).isWorkingRelease();
        if (requester.isDeveloper() && !working) {
            throw new IllegalArgumentException("Developers can only create a Code List in the Working release.");
        }
        if (!requester.isDeveloper() && working) {
            throw new IllegalArgumentException("End users cannot create a Code List in the Working release.");
        }

        CodeListManifestId codeListManifestId =
                command.create(request.releaseId(), request.basedCodeListManifestId());

        LogId logId = logCommand(requester).create(
                query(requester).getCodeListDetails(codeListManifestId), Added);
        command.updateLogId(codeListManifestId, logId);

        return codeListManifestId;
    }

    public boolean update(ScoreUser requester, UpdateCodeListRequest request) {

        var query = query(requester);
        CodeListManifestId codeListManifestId = request.codeListManifestId();

        CodeListDetailsRecord codeListDetails =
                query.getCodeListDetails(codeListManifestId);

        if (WIP != codeListDetails.state()) {
            throw new IllegalArgumentException("Only the code list in 'WIP' state can be modified.");
        }

        if (!codeListDetails.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the code list by the owner.");
        }
        if (request.namespaceId() == null) {
            throw new IllegalArgumentException("Namespace is required.");
        }
        if (!hasText(request.name())) {
            throw new IllegalArgumentException("Code list name cannot be empty.");
        }
        if (!hasText(request.listId())) {
            throw new IllegalArgumentException("Code list List ID cannot be empty.");
        }
        if (!hasText(request.versionId())) {
            throw new IllegalArgumentException("Code list version cannot be empty.");
        }
        for (var value : request.valueList()) {
            if (!hasText(value.value())) {
                throw new IllegalArgumentException("Code list value code cannot be empty.");
            }
            if (!hasText(value.meaning())) {
                throw new IllegalArgumentException("Code list value meaning cannot be empty.");
            }
        }

        var command = command(requester);

        // Update the main code list details
        boolean updated = command.update(
                codeListManifestId,
                request.name().trim(),
                request.versionId().trim(), request.listId().trim(),
                request.agencyIdListValueManifestId(),
                request.definition(), request.remark(),
                request.namespaceId(),
                request.deprecated(), request.extensible()
        );

        if (updated) {

            // Fetch existing values as a map
            Map<CodeListValueManifestId, CodeListValueDetailsRecord> existingValues = query
                    .getCodeListValueDetailsList(codeListManifestId)
                    .stream()
                    .collect(Collectors.toMap(CodeListValueDetailsRecord::codeListValueManifestId, Function.identity()));

            // Process updates and additions of code list values
            request.valueList().forEach(value -> {
                CodeListValueManifestId valueId = value.codeListValueManifestId();
                if (existingValues.containsKey(valueId)) {
                    command.updateValue(valueId,
                            value.value().trim(), value.meaning().trim(),
                            value.definition(),
                            value.deprecated()
                    );
                    existingValues.remove(valueId);
                } else {
                    // A newly added value cannot be deprecated (same rule as the UI).
                    if (Boolean.TRUE.equals(value.deprecated())) {
                        throw new IllegalArgumentException("A newly added value cannot be deprecated.");
                    }
                    command.createValue(codeListManifestId,
                            codeListDetails.codeListId(),
                            codeListDetails.release().releaseId(),
                            value.value().trim(), value.meaning().trim(),
                            value.definition(),
                            Boolean.TRUE.equals(value.deprecated()));
                }
            });

            // Remove any remaining (deleted) values
            existingValues.keySet().forEach(command::deleteValue);
        }

        LogId logId = logCommand(requester).create(
                query.getCodeListDetails(codeListManifestId), Modified);
        command.updateLogId(codeListManifestId, logId);

        return updated;
    }

    public boolean updateState(ScoreUser requester, CodeListManifestId codeListManifestId, CcState nextState) {
        return updateState(requester, codeListManifestId, nextState, null, null);
    }

    public boolean updateState(ScoreUser requester, CodeListManifestId codeListManifestId, CcState nextState, String comment) {
        return updateState(requester, codeListManifestId, nextState, comment, null);
    }

    public boolean updateState(ScoreUser requester, CodeListManifestId codeListManifestId, CcState nextState,
                               String comment, String projectFieldOptionOverride) {

        var query = query(requester);

        CodeListSummaryRecord codeListSummary =
                query.getCodeListSummary(codeListManifestId);

        CcState prevState = codeListSummary.state();
        if (!prevState.canMove(nextState)) {
            throw new IllegalArgumentException("The code list in '" + prevState + "' state cannot move to '" + nextState + "' state.");
        }

        boolean restore = prevState == Deleted && nextState == WIP;
        if (prevState == Deleted) {
            boolean isOwnerDeveloper = codeListSummary.owner().isDeveloper();
            boolean isRequesterDeveloper = requester.isDeveloper();

            if (isOwnerDeveloper != isRequesterDeveloper) {
                if (isOwnerDeveloper) {
                    throw new IllegalArgumentException("Only developers can restore this component.");
                } else {
                    throw new IllegalArgumentException("Only end-users can restore this component.");
                }
            }
        } else {
            if (!codeListSummary.owner().userId().equals(requester.userId()) && !prevState.isImplicitMove(nextState)) {
                throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
            }
        }

        if (!restore && nextState != Deleted && codeListSummary.namespaceId() == null) {
            throw new IllegalArgumentException("Namespace is required before changing the Code List state.");
        }

        if (prevState == WIP && nextState != Deleted) {
            // The Agency ID List can be deleted while this Code List is in WIP. The Code List has to drop or change the
            // reference before it leaves WIP, or it would be published with a list that is gone.
            String deletedAgencyIdListName =
                    query.getDeletedAgencyIdListName(codeListSummary.agencyIdListValueManifestId());
            if (deletedAgencyIdListName != null) {
                throw new IllegalArgumentException("The code list cannot move to '" + nextState +
                        "' state because its Agency ID List '" + deletedAgencyIdListName + "' is deleted. " +
                        "Restore the Agency ID List, or change or clear the Agency ID List Value.");
            }
        }

        if (nextState == Production) {
            // A finished Code List must not depend on a list that can still change or be deleted.
            String unfinishedAgencyIdListName =
                    query.getUnfinishedAgencyIdListName(codeListSummary.agencyIdListValueManifestId());
            if (unfinishedAgencyIdListName != null) {
                throw new IllegalArgumentException("The code list cannot move to '" + nextState +
                        "' state because its Agency ID List '" + unfinishedAgencyIdListName + "' is not in '" +
                        Production + "' or '" + Published + "' state yet.");
            }
        }

        ensureBieDependenciesForChangingState(requester, codeListSummary, nextState);

        var command = command(requester);

        boolean result = command.updateState(codeListManifestId, nextState);

        LogAction logAction = (Deleted == prevState && WIP == nextState) ? LogAction.Restored :
                ((Deleted == nextState) ? LogAction.Deleted : LogAction.Modified);
        LogId logId = logCommand(requester).create(
                query.getCodeListDetails(codeListManifestId), logAction);
        command.updateLogId(codeListManifestId, logId);

        if (result) {
            stateChangeEventPublisher.publish(
                    CcType.CODE_LIST, codeListManifestId, prevState, nextState, requester.userId(), comment, projectFieldOptionOverride);
        }

        return result;
    }

    /**
     * Rejects a code-list state change when any assigned BIE would become
     * incompatible with the requested next code-list state.
     */
    private void ensureBieDependenciesForChangingState(ScoreUser requester,
                                                       CodeListSummaryRecord codeListSummary,
                                                       CcState nextState) {
        if (codeListSummary == null || nextState == null) {
            return;
        }

        List<CodeListBieReferenceRecord> blockingBies = query(requester)
                .getAssignedBieSummaryList(codeListSummary.codeListManifestId()).stream()
                .filter(reference -> reference.topLevelAsbiep() != null)
                .filter(reference -> reference.topLevelAsbiep().state() != null)
                .filter(reference -> !CodeListStateLevel.isCompatible(
                        reference.topLevelAsbiep().state(),
                        nextState,
                        codeListSummary.owner()))
                .sorted(Comparator
                        .comparing((CodeListBieReferenceRecord reference) -> toName(reference.topLevelAsbiep()),
                                Comparator.nullsLast(String::compareToIgnoreCase))
                        .thenComparing(reference -> reference.topLevelAsbiep().guid().value()))
                .toList();
        if (blockingBies.isEmpty()) {
            return;
        }

        StringBuilder failureMessageBody = new StringBuilder()
                .append("\n---\n[**")
                .append(codeListSummary.name())
                .append("**](")
                .append("/code_list/").append(codeListSummary.codeListManifestId())
                .append(") cannot move to ")
                .append(nextState)
                .append(" because ")
                .append(toBlockingBieStateMessage(nextState, codeListSummary))
                .append("\n\n");
        for (CodeListBieReferenceRecord reference : blockingBies) {
            TopLevelAsbiepSummaryRecord topLevelAsbiep = reference.topLevelAsbiep();
            failureMessageBody.append("- [")
                    .append(toListItemLabel(topLevelAsbiep))
                    .append("](")
                    .append("/profile_bie/").append(topLevelAsbiep.topLevelAsbiepId())
                    .append(") (")
                    .append(toListItemIdentity(topLevelAsbiep))
                    .append(") - ")
                    .append(topLevelAsbiep.state()).append(" state")
                    .append("\n");
        }

        throw new IllegalArgumentException(toPlainTextStateFailureMessage(
                "Failed to update code list state", failureMessageBody.toString()));
    }

    /**
     * Returns the preferred user-facing BIE name for sorting and simple
     * messages.
     */
    private String toName(TopLevelAsbiepSummaryRecord topLevelAsbiep) {
        if (topLevelAsbiep == null) {
            return null;
        }
        return (topLevelAsbiep.displayName() != null && !topLevelAsbiep.displayName().isBlank()) ?
                topLevelAsbiep.displayName() :
                topLevelAsbiep.propertyTerm();
    }

    /**
     * Returns the rich label used in blocking-BIE bullet items.
     *
     * <p>When a display name exists, the property term is preserved as the
     * canonical BIE name and the display name is appended for disambiguation.</p>
     */
    private String toListItemLabel(TopLevelAsbiepSummaryRecord topLevelAsbiep) {
        if (topLevelAsbiep == null) {
            return null;
        }
        if (topLevelAsbiep.displayName() != null && !topLevelAsbiep.displayName().isBlank()) {
            return topLevelAsbiep.propertyTerm() + " (" + topLevelAsbiep.displayName() + ")";
        }
        return topLevelAsbiep.propertyTerm();
    }

    /**
     * Returns the secondary identifier block shown in blocking-BIE list items.
     *
     * <p>The GUID is always included. When the owner login ID is available, it
     * is appended so the user knows who to contact for the required follow-up
     * action.</p>
     */
    private String toListItemIdentity(TopLevelAsbiepSummaryRecord topLevelAsbiep) {
        if (topLevelAsbiep == null || topLevelAsbiep.guid() == null) {
            return null;
        }

        StringBuilder identity = new StringBuilder(topLevelAsbiep.guid().toString());
        if (topLevelAsbiep.owner() != null && hasLength(topLevelAsbiep.owner().loginId())) {
            identity.append(", owner: ").append(topLevelAsbiep.owner().loginId());
        }
        return identity.toString();
    }

    /**
     * Returns the summary sentence fragment used before the blocking BIE list.
     *
     * <p>The wording names the exact BIE state set required by the requested
     * future code-list state whenever that set is expressible.</p>
     */
    private String toBlockingBieStateMessage(CcState nextState, CodeListSummaryRecord codeListSummary) {
        List<org.oagi.score.gateway.http.api.bie_management.model.BieState> compatibleBieStates =
                CodeListStateLevel.compatibleBieStates(nextState, codeListSummary);
        if (compatibleBieStates.size() == 1) {
            return "the following related BIEs are not in '" + compatibleBieStates.get(0) + "' state:";
        }
        if (!compatibleBieStates.isEmpty()) {
            return "the following related BIEs are not in one of these states: " +
                    joinQuotedStates(compatibleBieStates) + ":";
        }
        return "the following related BIEs require a different compatible code list state:";
    }

    /**
     * Joins state names into a natural-language quoted list.
     */
    private String joinQuotedStates(List<?> states) {
        if (states == null || states.isEmpty()) {
            return "";
        }
        if (states.size() == 1) {
            return "'" + states.get(0) + "'";
        }
        if (states.size() == 2) {
            return "'" + states.get(0) + "' or '" + states.get(1) + "'";
        }
        return states.subList(0, states.size() - 1).stream()
                .map(state -> "'" + state + "'")
                .collect(Collectors.joining(", ")) +
                ", or '" + states.get(states.size() - 1) + "'";
    }

    /**
     * Removes markdown-style formatting from multi-line validation messages so
     * they can be safely returned through plain-text exception paths.
     */
    private String toPlainTextStateFailureMessage(String subject, String messageBody) {
        String plainTextMessageBody = messageBody
                .replace("\n---\n", "\n\n")
                .replaceAll("\\*\\*(.*?)\\*\\*", "$1")
                .replaceAll("\\[(.*?)\\]\\([^)]*\\)", "$1");
        return subject + "\n" + plainTextMessageBody.trim();
    }

    public void revise(ScoreUser requester, CodeListManifestId codeListManifestId) {
        revise(requester, codeListManifestId, false);
    }

    public void revise(ScoreUser requester, CodeListManifestId codeListManifestId, boolean recreateLog) {

        var query = query(requester);

        CodeListDetailsRecord prevCodeListDetails =
                query.getCodeListDetails(codeListManifestId);

        if (requester.isDeveloper()) {
            if (Published != prevCodeListDetails.state()) {
                throw new IllegalArgumentException("Only the core component in 'Published' state can be revised.");
            }
            if (!prevCodeListDetails.release().isWorkingRelease()) {
                throw new IllegalArgumentException("It only allows to revise the component in 'Working' branch for developers.");
            }
        } else {
            if (Production != prevCodeListDetails.state()) {
                throw new IllegalArgumentException("Only the core component in 'Production' state can be revised.");
            }
            if (prevCodeListDetails.release().isWorkingRelease()) {
                throw new IllegalArgumentException("It only allows to revise the component in non-'Working' branch for end-users.");
            }
        }

        if (!Objects.equals(prevCodeListDetails.owner().isDeveloper(), requester.isDeveloper())) {
            throw new IllegalArgumentException("It only allows to revise the component for users in the same roles.");
        }

        var command = command(requester);

        // a revision goes on from the log the Code List is in now
        if (prevCodeListDetails.log() == null) {
            if (!recreateLog) {
                throw new LogNotFoundException("The history (log) of this CODE_LIST cannot be found.");
            }
            LogId firstLogId = logCommand(requester).create(prevCodeListDetails, Added);
            command.updateLogId(codeListManifestId, firstLogId);
        }

        command.revise(codeListManifestId);

        LogId logId = logCommand(requester).create(
                query.getCodeListDetails(codeListManifestId), Revised);
        command.updateLogId(codeListManifestId, logId);
        // Publish the revise (released -> WIP) so the GitHub project fieldOption sync moves the linked issue
        // back into the in-progress fieldOption (issue #1533).
        stateChangeEventPublisher.publish(
                CcType.CODE_LIST, codeListManifestId, prevCodeListDetails.state(), WIP, requester.userId());
    }

    private void assertCancellable(ScoreUser requester, CodeListDetailsRecord codeListDetails) {
        if (CcState.WIP != codeListDetails.state()) {
            throw new IllegalArgumentException("The Code List '" + codeListDetails.name() + "' cannot be cancelled " +
                    "because it is in the '" + codeListDetails.state() + "' state. "
                    + "Only Code Lists in the 'WIP' state can be cancelled.");
        }

        if (requester.isDeveloper()) {
            if (!codeListDetails.release().isWorkingRelease()) {
                throw new IllegalArgumentException("It only allows to cancel the component in 'Working' branch for developers.");
            }
        } else {
            if (codeListDetails.release().isWorkingRelease()) {
                throw new IllegalArgumentException("It only allows to cancel the component in non-'Working' branch for end-users.");
            }
        }

        if (requester.isDeveloper() != codeListDetails.owner().isDeveloper()) {
            throw new IllegalArgumentException("It only allows to cancel the component for users in the same roles.");
        }
    }

    public void cancel(ScoreUser requester, CodeListManifestId codeListManifestId, String comment, String projectFieldOptionOverride) {
        cancel(requester, codeListManifestId, comment, projectFieldOptionOverride, false);
    }

    public void cancel(ScoreUser requester, CodeListManifestId codeListManifestId, String comment, String projectFieldOptionOverride,
                       boolean recreateLog) {

        CodeListDetailsRecord codeListDetails =
                query(requester).getCodeListDetails(codeListManifestId);

        if (codeListDetails == null) {
            throw new IllegalArgumentException("Not found a target Code List");
        }
        if (codeListDetails.log() != null && codeListDetails.log().revisionNum() == 1) {
            throw new IllegalArgumentException("Not found previous revision");
        }

        assertCancellable(requester, codeListDetails);

        CcState prevState = codeListDetails.state();

        var command = command(requester);

        command.cancel(codeListManifestId);

        LogId logId = logCommand(requester).revertToStableStateByReference(
                codeListDetails.guid(), CcType.CODE_LIST, recreateLog,
                // the history is gone: the Code List as it is now is revision 1
                () -> logCommand(requester).create(query(requester).getCodeListDetails(codeListManifestId), Added));
        command.updateLogId(codeListManifestId, logId);

        // Cancelling reverts WIP to the previously released revision. Publish it like an explicit state
        // change so any linked GitHub issues get the user-edited status comment (issue #1533 follow-up).
        CcState revertedTo = requester.isDeveloper() ? Published : Production;
        stateChangeEventPublisher.publish(
                CcType.CODE_LIST, codeListManifestId, prevState, revertedTo, requester.userId(), comment, projectFieldOptionOverride);
    }

    public boolean markAsDeleted(ScoreUser requester, CodeListManifestId codeListManifestId) {

        return updateState(requester, codeListManifestId, Deleted);
    }

    public boolean purge(ScoreUser requester, CodeListManifestId codeListManifestId) {

        CodeListSummaryRecord codeListSummary =
                query(requester).getCodeListSummary(codeListManifestId);

        if (!Deleted.equals(codeListSummary.state())) {
            throw new IllegalArgumentException("Only the Code List in 'Deleted' state can be deleted.");
        }
        if (codeListSummary.owner().isDeveloper() != requester.isDeveloper()) {
            if (codeListSummary.owner().isDeveloper()) {
                throw new IllegalArgumentException("Only developers can purge this Code List.");
            } else {
                throw new IllegalArgumentException("Only end-users can purge this Code List.");
            }
        }

        boolean result = command(requester).delete(codeListManifestId);
        if (result) {
            logCommand(requester).deleteByReference(codeListSummary.guid());
        }
        return result;
    }

    public boolean restore(ScoreUser requester, CodeListManifestId codeListManifestId) {

        return updateState(requester, codeListManifestId, WIP);
    }

    public void transferOwnership(ScoreUser requester, ScoreUser targetUser, CodeListManifestId codeListManifestId) {

        var query = query(requester);

        CodeListSummaryRecord codeListSummary =
                query.getCodeListSummary(codeListManifestId);

        if (!WIP.equals(codeListSummary.state())) {
            throw new IllegalArgumentException("Only the code list in 'WIP' state can be modified.");
        }

        if (!codeListSummary.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the code list by the owner.");
        }

        var command = command(requester);

        // Perform ownership transfer
        boolean success = command.updateOwnership(targetUser, codeListManifestId);

        if (!success) {
            throw new AccessDeniedException("Ownership transfer failed due to insufficient permissions.");
        }

        LogId logId = logCommand(requester).create(
                query.getCodeListDetails(codeListManifestId), Modified);
        command.updateLogId(codeListManifestId, logId);
    }

    public CodeListUpliftingResponse uplift(
            ScoreUser requester, CodeListManifestId codeListManifestId, ReleaseId targetReleaseId) {

        // The target release must be a release of the library that the Code List is in.
        var sourceLibraryId = query(requester).getCodeListDetails(codeListManifestId).release().libraryId();
        var targetLibraryId = repositoryFactory.releaseQueryRepository(requester)
                .getReleaseSummary(targetReleaseId).libraryId();
        if (!sourceLibraryId.equals(targetLibraryId)) {
            throw new IllegalArgumentException("The target release must be a release of the library of the Code List.");
        }

        var command = command(requester);
        Pair<CodeListManifestId, List<String>> result =
                command.uplift(requester, codeListManifestId, targetReleaseId);

        CodeListManifestId newCodeListManifestId = result.getFirst();
        var query = query(requester);
        LogId logId = logCommand(requester).create(
                query.getCodeListDetails(newCodeListManifestId), Added);
        command.updateLogId(newCodeListManifestId, logId);

        return new CodeListUpliftingResponse(result.getFirst(), result.getSecond());
    }

}
