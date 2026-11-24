package org.oagi.score.gateway.http.api.context_management.business_context.service;

import org.oagi.score.gateway.http.api.DataAccessForbiddenException;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.context_management.business_context.controller.payload.CreateBusinessContextRequest;
import org.oagi.score.gateway.http.api.context_management.business_context.controller.payload.UpdateBusinessContextRequest;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextId;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextValueId;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextValueRecord;
import org.oagi.score.gateway.http.api.context_management.business_context.repository.BusinessContextCommandRepository;
import org.oagi.score.gateway.http.api.context_management.business_context.repository.BusinessContextQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.oagi.score.gateway.http.common.model.ScoreRole.ADMINISTRATOR;
import static org.springframework.util.StringUtils.hasText;

/**
 * Service class for managing business contexts.
 * This service includes methods for creating, updating, and discarding business contexts.
 */
@Service
@Transactional
public class BusinessContextCommandService {

    @Autowired
    private RepositoryFactory repositoryFactory;

    @Autowired
    private ApplicationConfigurationQueryService configService;

    private BusinessContextCommandRepository command(ScoreUser requester) {
        return repositoryFactory.businessContextCommandRepository(requester);
    }

    // Mention Tenants in user-facing messages only on instances that use the Tenant feature.
    private boolean tenantEnabled(ScoreUser requester) {
        return configService.isTenantEnabled(requester);
    }

    private BusinessContextQueryRepository query(ScoreUser requester) {
        return repositoryFactory.businessContextQueryRepository(requester);
    }

    /**
     * Creates a new business context with the provided details and associated values.
     *
     * @param requester The user making the request.
     * @param request   The request containing the business context details.
     * @return The ID of the created business context.
     */
    public BusinessContextId create(ScoreUser requester, CreateBusinessContextRequest request) {

        if (!hasText(request.name())) {
            throw new IllegalArgumentException("Business context name cannot be empty.");
        }

        var command = command(requester);

        BusinessContextId businessContextId = command.create(request.name());

        // Create business context values
        request.businessContextValueList().forEach(valueRequest -> {
            command.createValue(businessContextId, valueRequest.contextSchemeValueId());
        });
        return businessContextId;
    }

    /**
     * Updates an existing business context with the new details provided in the request.
     * This includes updating the business context name and managing the context scheme values.
     *
     * @param requester The user making the request.
     * @param request   The request containing the updated business context details.
     */
    public void update(ScoreUser requester, UpdateBusinessContextRequest request) {

        if (!hasText(request.name())) {
            throw new IllegalArgumentException("Business context name cannot be empty.");
        }

        var command = command(requester);

        // Update the main business context details
        command.update(
                request.businessContextId(),
                request.name()
        );

        // Fetch existing values as a map
        Map<BusinessContextValueId, BusinessContextValueRecord> existingValues = query(requester)
                .getBusinessContextValueList(request.businessContextId())
                .stream()
                .collect(Collectors.toMap(BusinessContextValueRecord::businessContextValueId, Function.identity()));

        // Process updates and additions of business context values
        request.businessContextValueList().forEach(value -> {
            BusinessContextValueId valueId = value.businessContextValueId();
            if (existingValues.containsKey(valueId)) {
                command.updateValue(valueId, value.contextSchemeValueId());
                existingValues.remove(valueId);
            } else {
                command.createValue(request.businessContextId(), value.contextSchemeValueId());
            }
        });

        // Remove any remaining (deleted) values
        existingValues.keySet().forEach(command::deleteValue);
    }

    /**
     * Discards a business context by its ID.
     * The business context ID must not be null.
     *
     * @param requester         The user making the request.
     * @param businessContextId The ID of the business context to discard.
     * @return true if the discard operation was successful, false otherwise.
     * @throws IllegalArgumentException if the business context ID is null.
     */
    public boolean discard(ScoreUser requester, BusinessContextId businessContextId) {

        if (businessContextId == null) {
            throw new IllegalArgumentException("Business context ID must not be null.");
        }
        if (query(requester).isBusinessContextUsed(businessContextId)) {
            throw new IllegalArgumentException(
                    "Business context (ID: " + businessContextId + ") is in use by one or more "
                            + (tenantEnabled(requester) ? "BIEs or Tenants. Remove its assignments and Tenant memberships"
                            : "BIEs. Remove its assignments") + " before deletion.");
        }

        return discard(requester, Arrays.asList(businessContextId)) == 1;
    }

    /**
     * Discards one or more business contexts by their IDs.
     * The business context ID list must not be null or empty.
     *
     * @param requester             The user making the request.
     * @param businessContextIdList A collection of business context IDs to discard.
     * @return The number of business contexts successfully discarded.
     * @throws IllegalArgumentException if the business context ID list is null or empty.
     */
    public int discard(ScoreUser requester, Collection<BusinessContextId> businessContextIdList) {

        if (businessContextIdList == null || businessContextIdList.isEmpty()) {
            throw new IllegalArgumentException("Business context ID list must not be null or empty.");
        }

        // Filter out business contexts that are in use by any BIE or Tenant.
        var query = query(requester);
        List<BusinessContextId> deletableBusinessContexts = businessContextIdList.stream()
                .filter(id -> !query.isBusinessContextUsed(id))
                .collect(Collectors.toList());

        if (deletableBusinessContexts.isEmpty()) {
            throw new IllegalArgumentException(
                    "All provided business contexts are in use by one or more "
                            + (tenantEnabled(requester) ? "BIEs or Tenants. Remove their assignments and Tenant memberships"
                            : "BIEs. Remove their assignments") + " before deletion.");
        }

        return command(requester).delete(
                List.copyOf(deletableBusinessContexts)
        );
    }

    /**
     * Assigns a business context to a top-level ASBIEP.
     *
     * @param requester         The user making the request.
     * @param businessContextId The ID of the business context to assign.
     * @param topLevelAsbiepId  The ID of the top-level ASBIEP to assign the business context to.
     */
    public void assignBusinessContext(
            ScoreUser requester, BusinessContextId businessContextId, TopLevelAsbiepId topLevelAsbiepId) {

        // Issue #1312: non-owners may open a WIP BIE read-only, so guard this write.
        ensureRequesterMayEditWipBie(requester, topLevelAsbiepId);

        // Idempotent: if the assignment already exists, do nothing (avoids a duplicate-key failure).
        if (query(requester).isBusinessContextAssigned(businessContextId, topLevelAsbiepId)) {
            return;
        }

        command(requester).createAssignment(businessContextId, topLevelAsbiepId);
    }

    /**
     * Unassigns a business context from a top-level ASBIEP.
     *
     * @param requester         The user making the request.
     * @param businessContextId The ID of the business context to unassign.
     * @param topLevelAsbiepId  The ID of the top-level ASBIEP to unassign the business context from.
     */
    public void unassignBusinessContext(
            ScoreUser requester, BusinessContextId businessContextId, TopLevelAsbiepId topLevelAsbiepId) {

        // Issue #1312: non-owners may open a WIP BIE read-only, so guard this write.
        ensureRequesterMayEditWipBie(requester, topLevelAsbiepId);

        // A BIE must retain at least one business context; refuse to remove the last one.
        if (query(requester).countAssignments(topLevelAsbiepId) <= 1) {
            throw new IllegalArgumentException(
                    "A BIE must have at least one business context; the last business context cannot be removed.");
        }

        command(requester).deleteAssignment(businessContextId, topLevelAsbiepId);
    }

    /**
     * Ensures only the BIE owner (or an administrator) may change the business-context assignments
     * of a WIP BIE. Issue #1312 lets non-owners open a WIP BIE read-only; these assign/unassign
     * endpoints have no ownership check of their own, so this keeps the read-only view read-only.
     * Scoped to WIP so QA/Production assignment behavior is unchanged.
     */
    private void ensureRequesterMayEditWipBie(ScoreUser requester, TopLevelAsbiepId topLevelAsbiepId) {
        if (requester.hasRole(ADMINISTRATOR)) {
            return;
        }
        TopLevelAsbiepSummaryRecord topLevelAsbiep =
                repositoryFactory.topLevelAsbiepQueryRepository(requester).getTopLevelAsbiepSummary(topLevelAsbiepId);
        if (topLevelAsbiep != null && topLevelAsbiep.state() == BieState.WIP
                && !requester.userId().equals(topLevelAsbiep.owner().userId())) {
            throw new DataAccessForbiddenException("Only the owner can edit the BIE.");
        }
    }

    /**
     * Deletes the assignment of business contexts from a list of top-level ASBIEP IDs.
     *
     * @param requester            The user making the request.
     * @param topLevelAsbiepIdList A collection of top-level ASBIEP IDs to remove assignments for.
     * @return The number of assignments deleted.
     */
    public int discardAssignment(ScoreUser requester, Collection<TopLevelAsbiepId> topLevelAsbiepIdList) {
        return command(requester).deleteAssignmentList(topLevelAsbiepIdList);
    }

}
