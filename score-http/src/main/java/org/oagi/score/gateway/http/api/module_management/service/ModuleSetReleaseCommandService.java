package org.oagi.score.gateway.http.api.module_management.service;

import org.oagi.score.gateway.http.api.module_management.controller.payload.AssignCCToModuleRequest;
import org.oagi.score.gateway.http.api.module_management.controller.payload.CreateModuleSetReleaseRequest;
import org.oagi.score.gateway.http.api.module_management.controller.payload.UpdateModuleSetReleaseRequest;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSetReleaseDetailsRecord;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSetReleaseId;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSummaryRecord;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleManifestCommandRepository;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleSetReleaseCommandRepository;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleSetReleaseQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.oagi.score.gateway.http.api.module_management.service.ModuleManagementPermission.requireDeveloper;
import static org.springframework.util.StringUtils.hasText;

@Service
@Transactional
public class ModuleSetReleaseCommandService {

    @Autowired
    private RepositoryFactory repositoryFactory;

    private ModuleSetReleaseCommandRepository command(ScoreUser requester) {
        return repositoryFactory.moduleSetReleaseCommandRepository(requester);
    }

    private ModuleSetReleaseQueryRepository query(ScoreUser requester) {
        return repositoryFactory.moduleSetReleaseQueryRepository(requester);
    }

    private ModuleManifestCommandRepository moduleManifestCommand(ScoreUser requester) {
        return repositoryFactory.moduleManifestCommandRepository(requester);
    }

    public ModuleSetReleaseId create(ScoreUser requester, CreateModuleSetReleaseRequest request) {

        requireDeveloper(requester);

        if (request.baseModuleSetReleaseId() != null) {
            requireModulePathsOfCcAssignment(requester, request);
        }

        var command = command(requester);

        if (request.isDefault()) {
            command.disableDefaultFlag(request.releaseId());
        }

        String moduleSetReleaseName = request.name();
        if (!hasText(moduleSetReleaseName)) {
            moduleSetReleaseName = query(requester).getDefaultName(request.moduleSetId());
        } else {
            moduleSetReleaseName = moduleSetReleaseName.trim();
        }

        ModuleSetReleaseId moduleSetReleaseId = command.create(
                request.moduleSetId(), request.releaseId(), moduleSetReleaseName,
                request.description(), request.isDefault());

        if (request.baseModuleSetReleaseId() != null) {
            command.copyModuleCcManifest(
                    moduleSetReleaseId, request.baseModuleSetReleaseId());
        }

        return moduleSetReleaseId;
    }

    /**
     * The assignment of a Core Component copies the module that it is assigned to by its path, so the Module Set has to
     * have each path. A path that it lacks would be copied as no module, which the database refuses, so the creation is
     * refused here, with the paths.
     */
    private void requireModulePathsOfCcAssignment(ScoreUser requester, CreateModuleSetReleaseRequest request) {
        Set<String> modulePaths = repositoryFactory.moduleQueryRepository(requester)
                .getModuleSummaryList(request.moduleSetId()).stream()
                .map(ModuleSummaryRecord::path)
                .collect(Collectors.toSet());
        List<String> missing = moduleManifestCommand(requester)
                .getModulePathsToCopy(request.baseModuleSetReleaseId(), request.releaseId()).stream()
                .filter(path -> !modulePaths.contains(path))
                .toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("The CC assignment cannot be copied: the Module Set does not have " +
                    missing.size() + " of the module paths that the Module Set Release to copy from assigns " +
                    "Core Components to: " + String.join(", ", missing.subList(0, Math.min(missing.size(), 10))) +
                    ((missing.size() > 10) ? " and " + (missing.size() - 10) + " more" : "") +
                    ". Add them to the Module Set, or create the Module Set Release without copying the assignment.");
        }
    }

    public boolean update(ScoreUser requester, UpdateModuleSetReleaseRequest request) {

        requireDeveloper(requester);

        var query = query(requester);
        var command = command(requester);

        ModuleSetReleaseDetailsRecord moduleSetRelease =
                query.getModuleSetReleaseDetails(request.moduleSetReleaseId());

        if (request.isDefault()) {
            command.disableDefaultFlag(moduleSetRelease.release().releaseId());
        }

        String moduleSetReleaseName = request.name();
        if (!hasText(moduleSetReleaseName)) {
            moduleSetReleaseName = query.getDefaultName(moduleSetRelease.moduleSet().moduleSetId());
        } else {
            moduleSetReleaseName = moduleSetReleaseName.trim();
        }

        String moduleSetReleaseDescription = request.description();

        return command.update(request.moduleSetReleaseId(),
                moduleSetReleaseName, moduleSetReleaseDescription, request.isDefault());
    }

    public boolean discard(ScoreUser requester, ModuleSetReleaseId moduleSetReleaseId) {

        requireDeveloper(requester);

        return command(requester).delete(moduleSetReleaseId);
    }

    public void assignCc(ScoreUser requester, AssignCCToModuleRequest assignCCToModuleRequest) {

        requireDeveloper(requester);

        var command = moduleManifestCommand(requester);

        assignCCToModuleRequest.nodes().forEach(node -> {

            if (node.accManifestId() != null) {
                command.createAccModuleManifest(
                        node.accManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.asccpManifestId() != null) {
                command.createAsccpModuleManifest(
                        node.asccpManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.bccpManifestId() != null) {
                command.createBccpModuleManifest(
                        node.bccpManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.dtManifestId() != null) {
                command.createDtModuleManifest(
                        node.dtManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.codeListManifestId() != null) {
                command.createCodeListModuleManifest(
                        node.codeListManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.agencyIdListManifestId() != null) {
                command.createAgencyIdListModuleManifest(
                        node.agencyIdListManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.xbtManifestId() != null) {
                command.createXbtModuleManifest(
                        node.xbtManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            }
        });
    }

    public void unassignCc(ScoreUser requester, AssignCCToModuleRequest assignCCToModuleRequest) {

        requireDeveloper(requester);

        var command = moduleManifestCommand(requester);

        assignCCToModuleRequest.nodes().forEach(node -> {

            if (node.accManifestId() != null) {
                command.deleteAccModuleManifest(
                        node.accManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.asccpManifestId() != null) {
                command.deleteAsccpModuleManifest(
                        node.asccpManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.bccpManifestId() != null) {
                command.deleteBccpModuleManifest(
                        node.bccpManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.dtManifestId() != null) {
                command.deleteDtModuleManifest(
                        node.dtManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.codeListManifestId() != null) {
                command.deleteCodeListModuleManifest(
                        node.codeListManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.agencyIdListManifestId() != null) {
                command.deleteAgencyIdListModuleManifest(
                        node.agencyIdListManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            } else if (node.xbtManifestId() != null) {
                command.deleteXbtModuleManifest(
                        node.xbtManifestId(),
                        assignCCToModuleRequest.moduleId(), assignCCToModuleRequest.moduleSetReleaseId());
            }
        });
    }
}
