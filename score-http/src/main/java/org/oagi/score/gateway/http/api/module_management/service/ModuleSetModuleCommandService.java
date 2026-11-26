package org.oagi.score.gateway.http.api.module_management.service;

import org.oagi.score.gateway.http.api.module_management.controller.payload.CopyModuleSetModuleRequest;
import org.oagi.score.gateway.http.api.module_management.controller.payload.CreateModuleSetModuleRequest;
import org.oagi.score.gateway.http.api.module_management.controller.payload.UpdateModuleSetModuleRequest;
import org.oagi.score.gateway.http.api.module_management.model.ModuleId;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSetId;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSummaryRecord;
import org.oagi.score.gateway.http.api.module_management.model.ModuleType;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleCommandRepository;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import static org.oagi.score.gateway.http.api.module_management.model.ModuleType.DIRECTORY;
import static org.oagi.score.gateway.http.api.module_management.model.ModuleType.FILE;
import static org.oagi.score.gateway.http.api.module_management.service.ModuleManagementPermission.requireDeveloper;
import static org.springframework.util.StringUtils.hasLength;

@Service
@Transactional
public class ModuleSetModuleCommandService {

    private final String MODULE_PATH_SEPARATOR = "\\";

    @Autowired
    private RepositoryFactory repositoryFactory;

    private ModuleCommandRepository command(ScoreUser requester) {
        return repositoryFactory.moduleCommandRepository(requester);
    }

    private ModuleQueryRepository query(ScoreUser requester) {
        return repositoryFactory.moduleQueryRepository(requester);
    }

    public ModuleId create(ScoreUser requester, CreateModuleSetModuleRequest request) {

        requireDeveloper(requester);

        var query = query(requester);

        ModuleNameRules.requireValidName(request.name(), "module");

        if (query.hasDuplicateName(request.parentModuleId(), request.name())) {
            throw new IllegalArgumentException("Duplicate module name exist.");
        }

        ModuleSummaryRecord parentModule = null;
        if (request.parentModuleId() != null) {
            parentModule = query.getModule(request.parentModuleId());
            if (parentModule == null) {
                throw new IllegalArgumentException("The parent module does not exist.");
            }
        }

        return command(requester).create(
                request.moduleSetId(),
                (parentModule != null) ? parentModule.moduleId() : null,
                request.namespaceId(),
                (request.directory() ? DIRECTORY : FILE),
                childPath(query, parentModule, request.name()),
                request.name(),
                request.versionNum());
    }

    public boolean update(ScoreUser requester, UpdateModuleSetModuleRequest request) {

        requireDeveloper(requester);

        var query = query(requester);

        ModuleSummaryRecord module = query.getModule(request.moduleId());
        if (module == null) {
            throw new IllegalArgumentException("Cannot found a module record [moduleId=" + request.moduleId() + "]");
        }

        if (hasLength(request.name()) && !Objects.equals(request.name(), module.name())) {
            ModuleNameRules.requireValidName(request.name(), "module");
            // A change of letter case only must not match the module being renamed.
            if (query.hasDuplicateNameExcludingCurrent(module.moduleId(), module.parentModuleId(), request.name())) {
                throw new IllegalArgumentException("Duplicate module name exist.");
            }
        }

        // The path is always built from the names above the module, so saving a module again also repairs a path that
        // was stored wrongly, even when its name is not changed.
        String path = module.path();
        if (module.parentModuleId() != null) {
            String name = hasLength(request.name()) ? request.name() : module.name();
            path = childPath(query, query.getModule(module.parentModuleId()), name);
        }

        boolean updated = command(requester).update(
                request.moduleId(),
                request.namespaceId(),
                path,
                request.name(),
                request.versionNum());

        if (updated && module.type() == DIRECTORY) {
            propagateModulePath(requester, module.moduleId(), path);
        }

        return updated;
    }

    /** Gives the modules below a directory the path that its own path and their names make. */
    private void propagateModulePath(ScoreUser requester, ModuleId moduleId, String path) {

        var command = command(requester);

        for (ModuleSummaryRecord child : query(requester).getChildren(moduleId)) {
            String childPath = hasLength(path) ? path + MODULE_PATH_SEPARATOR + child.name() : child.name();
            if (!childPath.equals(child.path())) {
                command.updatePath(child.moduleId(), childPath);
            }
            if (child.type() == DIRECTORY) {
                propagateModulePath(requester, child.moduleId(), childPath);
            }
        }
    }

    /**
     * The path of a module with the given name under the parent, from the names of the parent and of the modules above
     * it, because the stored path of a parent may be wrong.
     */
    private String childPath(ModuleQueryRepository query, ModuleSummaryRecord parent, String name) {
        return childPath(modulePath(query, parent), name);
    }

    private String childPath(String parentPath, String name) {
        return hasLength(parentPath) ? parentPath + MODULE_PATH_SEPARATOR + name : name;
    }

    /** The path that the names of a module and of the modules above it make. The root module has no part in a path. */
    private String modulePath(ModuleQueryRepository query, ModuleSummaryRecord module) {
        Deque<String> names = new ArrayDeque<>();
        Set<ModuleId> visited = new HashSet<>();
        for (ModuleSummaryRecord ancestor = module;
             ancestor != null && ancestor.parentModuleId() != null && visited.add(ancestor.moduleId());
             ancestor = query.getModule(ancestor.parentModuleId())) {
            if (hasLength(ancestor.name())) {
                names.addFirst(ancestor.name());
            }
        }
        return String.join(MODULE_PATH_SEPARATOR, names);
    }

    public boolean discard(ScoreUser requester, ModuleId moduleId, ModuleSetId moduleSetId) {

        requireDeveloper(requester);

        ModuleSummaryRecord module = query(requester).getModule(moduleId);
        if (module == null) {
            throw new IllegalArgumentException("Cannot found a module record [moduleId=" + moduleId + "]");
        }

        return discard(requester, module);
    }

    private boolean discard(ScoreUser requester, ModuleSummaryRecord module) {
        if (module == null) {
            return false;
        }

        if (module.type() == DIRECTORY) {
            for (ModuleSummaryRecord child : query(requester).getChildren(module.moduleId())) {
                discard(requester, child);
            }
        }

        return command(requester).delete(
                module.moduleId());
    }

    public void copyModule(ScoreUser requester, CopyModuleSetModuleRequest request) {

        requireDeveloper(requester);

        var query = query(requester);

        ModuleSummaryRecord targetModule = query.getModule(request.targetModuleId());
        ModuleSummaryRecord parentModule = query.getModule(request.parentModuleId());

        // Copying a directory into itself or into one of its sub-directories would copy the copies again and again.
        for (ModuleSummaryRecord ancestor = parentModule; ancestor != null;
             ancestor = (ancestor.parentModuleId() != null) ? query.getModule(ancestor.parentModuleId()) : null) {
            if (ancestor.moduleId().equals(request.targetModuleId())) {
                throw new IllegalArgumentException(copyIntoItselfMessage(targetModule, parentModule));
            }
        }

        // The path of the destination is built once; the paths below it follow from the names that are copied.
        copyModule(requester, targetModule,
                new CopyDestination(parentModule.moduleSetId(), parentModule.moduleId(), modulePath(query, parentModule)), request.copySubModules());
    }

    /** Where a copy goes: the module that receives it and the path of that module. */
    private record CopyDestination(ModuleSetId moduleSetId, ModuleId moduleId, String path) {
    }

    private static String copyIntoItselfMessage(ModuleSummaryRecord targetModule, ModuleSummaryRecord parentModule) {
        String parentName = (parentModule.name() == null || parentModule.name().isEmpty()) ? "the root directory" : "'" + parentModule.name() + "'";
        String reason = targetModule.moduleId().equals(parentModule.moduleId())
                ? "it cannot be copied into itself"
                : "the destination " + parentName + " is inside it";
        return "Cannot copy '" + targetModule.name() + "' into " + parentName + ": " + reason
                + ". Choose a destination outside of the module being copied.";
    }

    private void copyModule(
            ScoreUser requester, ModuleSummaryRecord targetModule, CopyDestination destination, boolean copySubModules) {

        // A name that is stored already is carried over by a copy, so it is judged again.
        ModuleNameRules.requireValidName(targetModule.name(), "module");

        if (query(requester).hasDuplicateName(destination.moduleId(), targetModule.name())) {
            copyOverWriteModule(requester, targetModule, destination, copySubModules);
        } else {
            copyInsertModule(requester, targetModule, destination, copySubModules);
        }
    }

    private void copyOverWriteModule(
            ScoreUser requester, ModuleSummaryRecord targetModule, CopyDestination destination, boolean copySubModules) {

        var query = query(requester);

        ModuleSummaryRecord duplicated = query.getDuplicateModule(destination.moduleId(), targetModule.name());
        if (duplicated == null) {
            copyInsertModule(requester, targetModule, destination, copySubModules);
            return;
        }

        var command = command(requester);
        CopyDestination duplicatedDestination = new CopyDestination(duplicated.moduleSetId(), duplicated.moduleId(), childPath(destination.path(), targetModule.name()));

        if (duplicated.type() == ModuleType.FILE) {
            if (targetModule.type() == ModuleType.FILE) {
                command.updateVersionNumAndNamespaceId(duplicated.moduleId(),
                        targetModule.namespaceId(), targetModule.versionNum());
            } else {
                command.updateVersionNumAndNamespaceIdAndType(duplicated.moduleId(),
                        targetModule.namespaceId(), targetModule.versionNum(), ModuleType.DIRECTORY);
                if (copySubModules) {
                    query.getChildren(targetModule.moduleId()).forEach(child ->
                            copyModule(requester, child, duplicatedDestination, copySubModules));
                }
            }
        } else {
            if (targetModule.type() == ModuleType.FILE) {
                discard(requester, duplicated);
                copyInsertModule(requester, targetModule, destination, copySubModules);
            } else {
                command.updateVersionNumAndNamespaceId(duplicated.moduleId(),
                        targetModule.namespaceId(), targetModule.versionNum());
                if (copySubModules) {
                    query.getChildren(targetModule.moduleId()).forEach(child ->
                            copyModule(requester, child, duplicatedDestination, copySubModules));
                }
            }
        }
    }

    /** The name of the module is judged by the caller: {@link #copyModule} or, for the modules below, this method. */
    private void copyInsertModule(
            ScoreUser requester, ModuleSummaryRecord targetModule, CopyDestination destination, boolean copySubModules) {
        String path = childPath(destination.path(), targetModule.name());

        ModuleId createdModuleId = command(requester).create(
                destination.moduleSetId(), destination.moduleId(), targetModule.namespaceId(),
                targetModule.type(), path, targetModule.name(), targetModule.versionNum());
        if (copySubModules) {
            // The created module is the destination of its children, and its path is known: nothing is read back.
            CopyDestination created = new CopyDestination(destination.moduleSetId(), createdModuleId, path);
            query(requester).getChildren(targetModule.moduleId()).forEach(child -> {
                ModuleNameRules.requireValidName(child.name(), "module");
                copyInsertModule(requester, child, created, copySubModules);
            });
        }
    }

}
