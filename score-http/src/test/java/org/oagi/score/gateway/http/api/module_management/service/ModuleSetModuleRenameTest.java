package org.oagi.score.gateway.http.api.module_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.module_management.controller.payload.UpdateModuleSetModuleRequest;
import org.oagi.score.gateway.http.api.module_management.model.ModuleId;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSetId;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSummaryRecord;
import org.oagi.score.gateway.http.api.module_management.model.ModuleType;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleCommandRepository;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ModuleSetModuleRenameTest {

    private static final ModuleSetId SET = new ModuleSetId(BigInteger.ONE);
    private static final ModuleId ROOT = new ModuleId(BigInteger.valueOf(1));
    private static final ModuleId FILE = new ModuleId(BigInteger.valueOf(2));

    private final ScoreUser requester =
            new ScoreUser(new UserId(BigInteger.ONE), "dev", "Dev", null, false, List.of(ScoreRole.DEVELOPER));
    private final ModuleQueryRepository query = mock(ModuleQueryRepository.class);
    private final ModuleCommandRepository command = mock(ModuleCommandRepository.class);
    private ModuleSetModuleCommandService service;

    @BeforeEach
    void setUp() {
        when(query.getModule(FILE)).thenReturn(
                new ModuleSummaryRecord(FILE, SET, ROOT, ModuleType.FILE, "name", null, null, "name", null));
        RepositoryFactory repositories = mock(RepositoryFactory.class);
        when(repositories.moduleQueryRepository(any())).thenReturn(query);
        when(repositories.moduleCommandRepository(any())).thenReturn(command);
        service = new ModuleSetModuleCommandService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);
    }

    @Test
    void renamesAModuleByLetterCaseOnly() {
        // The database compares names case-insensitively, so a lookup that includes the module itself finds it.
        when(query.hasDuplicateName(ROOT, "Name")).thenReturn(true);

        service.update(requester, new UpdateModuleSetModuleRequest(FILE, SET, null, "Name", null));

        verify(command).update(FILE, null, "Name", "Name", null);
    }

    @Test
    void rejectsTheNameOfASibling() {
        when(query.hasDuplicateNameExcludingCurrent(FILE, ROOT, "sibling")).thenReturn(true);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.update(requester, new UpdateModuleSetModuleRequest(FILE, SET, null, "sibling", null)));

        assertEquals("Duplicate module name exist.", ex.getMessage());
        verifyNoInteractions(command);
    }
}
