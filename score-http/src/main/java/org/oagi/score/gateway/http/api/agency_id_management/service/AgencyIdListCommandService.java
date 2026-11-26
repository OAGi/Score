package org.oagi.score.gateway.http.api.agency_id_management.service;

import org.oagi.score.gateway.http.api.agency_id_management.controller.payload.CreateAgencyIdListRequest;
import org.oagi.score.gateway.http.api.agency_id_management.controller.payload.UpdateAgencyIdListRequest;
import org.oagi.score.gateway.http.api.agency_id_management.model.*;
import org.oagi.score.gateway.http.api.agency_id_management.repository.AgencyIdListCommandRepository;
import org.oagi.score.gateway.http.api.agency_id_management.repository.AgencyIdListQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.CcType;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentStateChangeEventPublisher;
import org.oagi.score.gateway.http.api.log_management.model.LogAction;
import org.oagi.score.gateway.http.api.log_management.model.LogId;
import org.oagi.score.gateway.http.api.log_management.model.LogNotFoundException;
import org.oagi.score.gateway.http.api.log_management.repository.LogCommandRepository;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.oagi.score.gateway.http.api.cc_management.model.CcState.Deleted;
import static org.oagi.score.gateway.http.api.cc_management.model.CcState.WIP;
import static org.oagi.score.gateway.http.api.log_management.model.LogAction.*;
import static org.springframework.util.StringUtils.hasText;

@Service
@Transactional
public class AgencyIdListCommandService {

    @Autowired
    private RepositoryFactory repositoryFactory;

    @Autowired
    private ComponentStateChangeEventPublisher stateChangeEventPublisher;

    private AgencyIdListCommandRepository command(ScoreUser requester) {
        return repositoryFactory.agencyIdListCommandRepository(requester);
    }

    private AgencyIdListQueryRepository query(ScoreUser requester) {
        return repositoryFactory.agencyIdListQueryRepository(requester);
    }

    private LogCommandRepository logCommand(ScoreUser requester) {
        return repositoryFactory.logCommandRepository(requester);
    }

    public AgencyIdListManifestId create(ScoreUser requester, CreateAgencyIdListRequest request) {

        var command = command(requester);

        // A developer makes a list in the Working release, and an end user in another release.
        ReleaseId releaseId = (request.basedAgencyIdListManifestId() != null)
                ? query(requester).getAgencyIdListReleaseId(request.basedAgencyIdListManifestId())
                : request.releaseId();
        boolean working = repositoryFactory.releaseQueryRepository(requester).getReleaseSummary(releaseId).isWorkingRelease();
        if (requester.isDeveloper() && !working) {
            throw new IllegalArgumentException("Developers can only create an Agency ID List in the Working release.");
        }
        if (!requester.isDeveloper() && working) {
            throw new IllegalArgumentException("End users cannot create an Agency ID List in the Working release.");
        }

        // A developer has one Agency ID List in a release, as when a deleted one is restored.
        if (requester.isDeveloper() && request.basedAgencyIdListManifestId() == null
                && query(requester).countActiveAgencyIdLists(releaseId) > 0) {
            throw new IllegalArgumentException("Another active Agency ID List has been found. Only one Agency ID List for developers is allowed.");
        }

        AgencyIdListManifestId agencyIdListManifestId =
                command.create(request.releaseId(), request.basedAgencyIdListManifestId());

        LogId logId = logCommand(requester).create(
                query(requester).getAgencyIdListDetails(agencyIdListManifestId), Added);
        command.updateLogId(agencyIdListManifestId, logId);

        return agencyIdListManifestId;
    }

    public boolean update(ScoreUser requester, UpdateAgencyIdListRequest request) {

        var query = query(requester);
        AgencyIdListManifestId agencyIdListManifestId = request.agencyIdListManifestId();

        AgencyIdListDetailsRecord agencyIdListDetails =
                query.getAgencyIdListDetails(agencyIdListManifestId);

        if (WIP != agencyIdListDetails.state()) {
            throw new IllegalArgumentException("Only the core component in 'WIP' state can be modified.");
        }

        if (!agencyIdListDetails.owner().userId().equals(requester.userId())) {
            throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
        }
        if (request.namespaceId() == null) {
            throw new IllegalArgumentException("Namespace is required.");
        }
        if (!hasText(request.name())) {
            throw new IllegalArgumentException("Agency ID list name cannot be empty.");
        }
        if (!hasText(request.listId())) {
            throw new IllegalArgumentException("Agency ID list List ID cannot be empty.");
        }
        if (!hasText(request.versionId())) {
            throw new IllegalArgumentException("Agency ID list version cannot be empty.");
        }
        if (request.valueList() != null) {
            for (var value : request.valueList()) {
                if (!hasText(value.value())) {
                    throw new IllegalArgumentException("Agency ID list value cannot be empty.");
                }
                if (!hasText(value.name())) {
                    throw new IllegalArgumentException("Agency ID list value meaning cannot be empty.");
                }
            }
        }

        if (request.agencyIdListValueManifestId() != null && request.valueList() != null
                && request.valueList().stream().noneMatch(value ->
                request.agencyIdListValueManifestId().equals(value.agencyIdListValueManifestId()))) {
            throw new IllegalArgumentException("The chosen Agency ID List Value is not one of the values of the list.");
        }

        var command = command(requester);

        // Update the main agency ID list details
        boolean updated = command.update(
                agencyIdListManifestId,
                request.name().trim(),
                request.versionId().trim(), request.listId().trim(),
                request.agencyIdListValueManifestId(),
                request.definition(), request.remark(),
                request.namespaceId(),
                request.deprecated()
        );

        if (updated) {

            // Fetch existing values as a map
            Map<AgencyIdListValueManifestId, AgencyIdListValueDetailsRecord> existingValues = query
                    .getAgencyIdListValueDetailsList(agencyIdListManifestId)
                    .stream()
                    .collect(Collectors.toMap(AgencyIdListValueDetailsRecord::agencyIdListValueManifestId, Function.identity()));


            // Issue #1647
            // Only one 'developer default' and one 'user default' are allowed.
            long developerDefaultCount = request.valueList().stream()
                    .filter(e -> Boolean.TRUE.equals(e.developerDefault())).count();
            if (developerDefaultCount > 1) {
                throw new IllegalArgumentException("Only one value can be flagged as 'developer default'.");
            }
            long userDefaultCount = request.valueList().stream()
                    .filter(e -> Boolean.TRUE.equals(e.userDefault())).count();
            if (userDefaultCount > 1) {
                throw new IllegalArgumentException("Only one value can be flagged as 'user default'.");
            }

            // Process updates and additions of agency ID list values
            request.valueList().forEach(value -> {
                AgencyIdListValueManifestId valueId = value.agencyIdListValueManifestId();
                boolean developerDefault = Boolean.TRUE.equals(value.developerDefault());
                boolean userDefault = Boolean.TRUE.equals(value.userDefault());
                if (existingValues.containsKey(valueId)) {
                    command.updateValue(valueId,
                            value.value(), value.name(),
                            value.definition(),
                            value.deprecated(),
                            developerDefault, userDefault
                    );
                    existingValues.remove(valueId);
                } else {
                    // A newly added value cannot be deprecated (same rule as the UI).
                    if (Boolean.TRUE.equals(value.deprecated())) {
                        throw new IllegalArgumentException("A newly added value cannot be deprecated.");
                    }
                    command.createValue(agencyIdListManifestId,
                            agencyIdListDetails.agencyIdListId(),
                            agencyIdListDetails.release().releaseId(),
                            value.value(), value.name(),
                            value.definition(),
                            Boolean.TRUE.equals(value.deprecated()),
                            developerDefault, userDefault);
                }
            });

            // Remove any remaining (deleted) values
            existingValues.keySet().forEach(command::deleteValue);
        }

        LogId logId = logCommand(requester).create(
                query.getAgencyIdListDetails(agencyIdListManifestId), Modified);
        command.updateLogId(agencyIdListManifestId, logId);

        return updated;
    }

    public boolean updateState(ScoreUser requester, AgencyIdListManifestId agencyIdListManifestId, CcState nextState) {
        return updateState(requester, agencyIdListManifestId, nextState, null, null);
    }

    public boolean updateState(ScoreUser requester, AgencyIdListManifestId agencyIdListManifestId, CcState nextState, String comment) {
        return updateState(requester, agencyIdListManifestId, nextState, comment, null);
    }

    public boolean updateState(ScoreUser requester, AgencyIdListManifestId agencyIdListManifestId, CcState nextState,
                               String comment, String projectFieldOptionOverride) {

        var query = query(requester);

        AgencyIdListSummaryRecord agencyIdListSummary =
                query.getAgencyIdListSummary(agencyIdListManifestId);

        CcState prevState = agencyIdListSummary.state();
        if (!prevState.canMove(nextState)) {
            throw new IllegalArgumentException("The core component in '" + prevState + "' state cannot move to '" + nextState + "' state.");
        }

        boolean restore = prevState == Deleted && nextState == WIP;
        if (prevState == Deleted) {
            boolean isOwnerDeveloper = agencyIdListSummary.owner().isDeveloper();
            boolean isRequesterDeveloper = requester.isDeveloper();

            if (isOwnerDeveloper != isRequesterDeveloper) {
                if (isOwnerDeveloper) {
                    throw new IllegalArgumentException("Only developers can restore this component.");
                } else {
                    throw new IllegalArgumentException("Only end-users can restore this component.");
                }
            }

            // Issue #1647
            if (isOwnerDeveloper) {
                int countActiveAgencyIdLists = query.countActiveAgencyIdLists(
                        agencyIdListSummary.agencyIdListManifestId());
                if (countActiveAgencyIdLists > 0) {
                    throw new IllegalArgumentException("Another active Agency ID List has been found. Only one Agency ID List for developers is allowed.");
                }
            }
        } else {
            if (!agencyIdListSummary.owner().userId().equals(requester.userId()) && !prevState.isImplicitMove(nextState)) {
                throw new IllegalArgumentException("It only allows to modify the core component by the owner.");
            }
        }

        if (!restore && nextState != Deleted && agencyIdListSummary.namespaceId() == null) {
            throw new IllegalArgumentException("Namespace is required before changing the Agency ID List state.");
        }

        if (nextState == Deleted) {
            // A Code List, or another Agency ID List, that is no longer in WIP cannot be edited to drop the reference,
            // so the list it uses has to stay. One in WIP can still be changed, and is told that the list is deleted.
            java.util.List<String> users = query.getComponentsBeyondWipUsingValuesOf(agencyIdListManifestId);
            if (!users.isEmpty()) {
                throw new IllegalArgumentException(
                        "The Agency ID List cannot be deleted while its values are in use by " +
                                namesOf(users) + ", which are not in WIP state.");
            }
        }

        var command = command(requester);

        boolean result = command.updateState(agencyIdListManifestId, nextState);

        LogAction logAction = (Deleted == prevState && WIP == nextState) ? LogAction.Restored :
                ((Deleted == nextState) ? LogAction.Deleted : LogAction.Modified);
        LogId logId = logCommand(requester).create(
                query.getAgencyIdListDetails(agencyIdListManifestId), logAction);
        command.updateLogId(agencyIdListManifestId, logId);

        if (result) {
            stateChangeEventPublisher.publish(
                    CcType.AGENCY_ID_LIST, agencyIdListManifestId, prevState, nextState, requester.userId(), comment, projectFieldOptionOverride);
        }

        return result;
    }

    public void revise(ScoreUser requester, AgencyIdListManifestId agencyIdListManifestId) {
        revise(requester, agencyIdListManifestId, false);
    }

    public void revise(ScoreUser requester, AgencyIdListManifestId agencyIdListManifestId, boolean recreateLog) {

        var query = query(requester);

        AgencyIdListDetailsRecord prevAgencyIdListDetails =
                query.getAgencyIdListDetails(agencyIdListManifestId);

        if (requester.isDeveloper()) {
            if (CcState.Published != prevAgencyIdListDetails.state()) {
                throw new IllegalArgumentException("Only the core component in 'Published' state can be revised.");
            }
            if (!prevAgencyIdListDetails.release().isWorkingRelease()) {
                throw new IllegalArgumentException("It only allows to revise the component in 'Working' branch for developers.");
            }
        } else {
            if (CcState.Production != prevAgencyIdListDetails.state()) {
                throw new IllegalArgumentException("Only the core component in 'Production' state can be revised.");
            }
            if (prevAgencyIdListDetails.release().isWorkingRelease()) {
                throw new IllegalArgumentException("It only allows to revise the component in non-'Working' branch for end-users.");
            }
        }

        if (!Objects.equals(prevAgencyIdListDetails.owner().isDeveloper(), requester.isDeveloper())) {
            throw new IllegalArgumentException("It only allows to revise the component for users in the same roles.");
        }

        var command = command(requester);

        // a revision goes on from the log the Agency ID List is in now
        if (prevAgencyIdListDetails.log() == null) {
            if (!recreateLog) {
                throw new LogNotFoundException("The history (log) of this AGENCY_ID_LIST cannot be found.");
            }
            LogId firstLogId = logCommand(requester).create(prevAgencyIdListDetails, Added);
            command.updateLogId(agencyIdListManifestId, firstLogId);
        }

        command.revise(agencyIdListManifestId);

        LogId logId = logCommand(requester).create(
                query.getAgencyIdListDetails(agencyIdListManifestId), Revised);
        command.updateLogId(agencyIdListManifestId, logId);
        // Publish the revise (released -> WIP) so the GitHub project fieldOption sync moves the linked issue
        // back into the in-progress fieldOption (issue #1533).
        stateChangeEventPublisher.publish(
                CcType.AGENCY_ID_LIST, agencyIdListManifestId, prevAgencyIdListDetails.state(),
                CcState.WIP, requester.userId());
    }

    private void assertCancellable(ScoreUser requester, AgencyIdListDetailsRecord agencyIdListDetails) {
        if (CcState.WIP != agencyIdListDetails.state()) {
            throw new IllegalArgumentException("The Agency ID List '" + agencyIdListDetails.name() + "' cannot be cancelled " +
                    "because it is in the '" + agencyIdListDetails.state() + "' state. "
                    + "Only Agency ID Lists in the 'WIP' state can be cancelled.");
        }

        if (requester.isDeveloper()) {
            if (!agencyIdListDetails.release().isWorkingRelease()) {
                throw new IllegalArgumentException("It only allows to cancel the component in 'Working' branch for developers.");
            }
        } else {
            if (agencyIdListDetails.release().isWorkingRelease()) {
                throw new IllegalArgumentException("It only allows to cancel the component in non-'Working' branch for end-users.");
            }
        }

        if (requester.isDeveloper() != agencyIdListDetails.owner().isDeveloper()) {
            throw new IllegalArgumentException("It only allows to cancel the component for users in the same roles.");
        }
    }

    public void cancel(ScoreUser requester, AgencyIdListManifestId agencyIdListManifestId, String comment, String projectFieldOptionOverride) {
        cancel(requester, agencyIdListManifestId, comment, projectFieldOptionOverride, false);
    }

    public void cancel(ScoreUser requester, AgencyIdListManifestId agencyIdListManifestId, String comment, String projectFieldOptionOverride,
                       boolean recreateLog) {

        AgencyIdListDetailsRecord agencyIdListDetails =
                query(requester).getAgencyIdListDetails(agencyIdListManifestId);

        if (agencyIdListDetails == null) {
            throw new IllegalArgumentException("Not found a target Agency Id List");
        }
        if (agencyIdListDetails.log() != null && agencyIdListDetails.log().revisionNum() == 1) {
            throw new IllegalArgumentException("Not found previous revision");
        }

        assertCancellable(requester, agencyIdListDetails);

        CcState prevState = agencyIdListDetails.state();

        var command = command(requester);

        command.cancel(agencyIdListManifestId);

        LogId logId = logCommand(requester).revertToStableStateByReference(
                agencyIdListDetails.guid(), CcType.AGENCY_ID_LIST, recreateLog,
                // the history is gone: the Agency ID List as it is now is revision 1
                () -> logCommand(requester).create(query(requester).getAgencyIdListDetails(agencyIdListManifestId), Added));
        command.updateLogId(agencyIdListManifestId, logId);

        // Cancelling reverts WIP to the previously released revision. Publish it like an explicit state
        // change so any linked GitHub issues get the user-edited status comment (issue #1533 follow-up).
        CcState revertedTo = requester.isDeveloper() ? CcState.Published : CcState.Production;
        stateChangeEventPublisher.publish(
                CcType.AGENCY_ID_LIST, agencyIdListManifestId, prevState, revertedTo, requester.userId(), comment, projectFieldOptionOverride);
    }

    public boolean markAsDeleted(ScoreUser requester, AgencyIdListManifestId agencyIdListManifestId) {

        return updateState(requester, agencyIdListManifestId, Deleted);
    }

    /** The first ten of the names, and how many are left out. */
    private static String namesOf(java.util.List<String> users) {
        return String.join(", ", users.subList(0, Math.min(users.size(), 10))) +
                ((users.size() > 10) ? " and " + (users.size() - 10) + " more" : "");
    }

    public boolean purge(ScoreUser requester, AgencyIdListManifestId agencyIdListManifestId) {

        AgencyIdListSummaryRecord agencyIdListSummary =
                query(requester).getAgencyIdListSummary(agencyIdListManifestId);

        if (!CcState.Deleted.equals(agencyIdListSummary.state())) {
            throw new IllegalArgumentException("Only the Agency ID List in 'Deleted' state can be deleted.");
        }
        if (agencyIdListSummary.owner().isDeveloper() != requester.isDeveloper()) {
            if (agencyIdListSummary.owner().isDeveloper()) {
                throw new IllegalArgumentException("Only developers can purge this Agency ID List.");
            } else {
                throw new IllegalArgumentException("Only end-users can purge this Agency ID List.");
            }
        }
        java.util.List<String> users = query(requester).getComponentsUsingValuesOf(agencyIdListManifestId);
        if (!users.isEmpty()) {
            throw new IllegalArgumentException("The Agency ID List cannot be purged while its values are in use by " +
                    namesOf(users) + ".");
        }

        boolean result = command(requester).delete(agencyIdListManifestId);
        if (result) {
            logCommand(requester).deleteByReference(agencyIdListSummary.guid());
        }
        return result;
    }

    public boolean restore(ScoreUser requester, AgencyIdListManifestId agencyIdListManifestId) {

        return updateState(requester, agencyIdListManifestId, WIP);
    }

    public void transferOwnership(
            ScoreUser requester, ScoreUser targetUser, AgencyIdListManifestId agencyIdListManifestId) {

        if (targetUser == null) {
            throw new IllegalArgumentException("You must specify a target user.");
        }

        var query = query(requester);

        AgencyIdListSummaryRecord agencyIdListSummary =
                query.getAgencyIdListSummary(agencyIdListManifestId);

        if (!requester.isAdministrator()) {
            if (!WIP.equals(agencyIdListSummary.state())) {
                throw new IllegalArgumentException("Only the agency ID list in 'WIP' state can be modified.");
            }

            if (!agencyIdListSummary.owner().userId().equals(requester.userId())) {
                throw new IllegalArgumentException("It only allows to modify the agency ID list by the owner.");
            }
        }

        if (agencyIdListSummary.owner().userId().equals(targetUser.userId())) {
            throw new IllegalArgumentException("You already own this agency ID list.");
        }

        var command = command(requester);

        // Perform ownership transfer
        boolean success = command.updateOwnership(targetUser, agencyIdListManifestId);

        if (!success) {
            throw new AccessDeniedException("Ownership transfer failed due to insufficient permissions.");
        }

        LogId logId = logCommand(requester).create(
                query.getAgencyIdListDetails(agencyIdListManifestId), Modified);
        command.updateLogId(agencyIdListManifestId, logId);
    }

}
