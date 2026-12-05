package org.oagi.score.gateway.http.api.module_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.module_management.controller.payload.CopyModuleSetModuleRequest;
import org.oagi.score.gateway.http.api.module_management.controller.payload.CreateModuleSetModuleRequest;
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

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * A module name is a part of a path in an export, and the path is always built from the names above the module.
 */
class ModuleSetModuleNamePathTest {

    private static final ModuleSetId SET = new ModuleSetId(BigInteger.ONE);
    private static final ModuleId ROOT = new ModuleId(BigInteger.valueOf(1));
    private static final ModuleId DIR = new ModuleId(BigInteger.valueOf(2));
    private static final ModuleId SUB = new ModuleId(BigInteger.valueOf(3));
    private static final ModuleId FILE = new ModuleId(BigInteger.valueOf(4));
    private static final ModuleId SOURCE = new ModuleId(BigInteger.valueOf(5));

    private final ScoreUser requester =
            new ScoreUser(new UserId(BigInteger.ONE), "dev", "Dev", null, false, List.of(ScoreRole.DEVELOPER));
    private final ModuleQueryRepository query = mock(ModuleQueryRepository.class);
    private final ModuleCommandRepository command = mock(ModuleCommandRepository.class);
    private ModuleSetModuleCommandService service;

    private static ModuleSummaryRecord module(ModuleId id, ModuleId parent, ModuleType type, String path, String name) {
        return new ModuleSummaryRecord(id, SET, parent, type, path, null, null, name, null);
    }

    @BeforeEach
    void setUp() {
        RepositoryFactory repositories = mock(RepositoryFactory.class);
        when(repositories.moduleQueryRepository(any())).thenReturn(query);
        when(repositories.moduleCommandRepository(any())).thenReturn(command);
        service = new ModuleSetModuleCommandService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);

        when(query.getModule(ROOT)).thenReturn(module(ROOT, null, ModuleType.DIRECTORY, "", ""));
        // The paths that are stored here are wrong: the directory has the path of another one.
        when(query.getModule(DIR)).thenReturn(module(DIR, ROOT, ModuleType.DIRECTORY, "wrong", "dir"));
        when(query.getModule(SUB)).thenReturn(module(SUB, DIR, ModuleType.DIRECTORY, "wrong\\sub", "sub"));
        when(query.getModule(FILE)).thenReturn(module(FILE, SUB, ModuleType.FILE, "bot-scan three\\bot-scan backB", "file"));
        when(command.update(any(), any(), anyString(), any(), any())).thenReturn(true);
    }

    @Test
    void rejectsANewModuleWhoseNameHasAPathSeparatorOrIsADotSegment() {
        for (String name : new String[]{"a\\b", "a/b", "..", "."}) {
            assertThrows(IllegalArgumentException.class, () -> service.create(requester,
                    new CreateModuleSetModuleRequest(SET, DIR, null, false, name, "1.0")));
        }
        verify(command, never()).create(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void buildsThePathOfANewModuleFromTheNamesAboveIt() {
        service.create(requester, new CreateModuleSetModuleRequest(SET, SUB, null, false, "new", "1.0"));

        verify(command).create(SET, SUB, null, ModuleType.FILE, "dir\\sub\\new", "new", "1.0");
    }

    @Test
    void rejectsARenameToAnInvalidName() {
        for (String name : new String[]{"a\\b", "x/y", "..", "a:b"}) {
            assertThrows(IllegalArgumentException.class, () -> service.update(requester,
                    new UpdateModuleSetModuleRequest(FILE, SET, null, name, null)));
        }
        verify(command, never()).update(any(), any(), any(), any(), any());
    }

    @Test
    void savingAgainWithoutAChangeOfNameRepairsAStalePath() {
        service.update(requester, new UpdateModuleSetModuleRequest(FILE, SET, null, "file", null));

        verify(command).update(FILE, null, "dir\\sub\\file", "file", null);
    }

    @Test
    void savingADirectoryRepairsThePathsBelowItIncludingABadParentPath() {
        ModuleSummaryRecord child = module(FILE, SUB, ModuleType.FILE, "wrong\\sub\\file", "file");
        when(query.getChildren(SUB)).thenReturn(List.of(child));

        service.update(requester, new UpdateModuleSetModuleRequest(SUB, SET, null, "sub", null));

        verify(command).update(SUB, null, "dir\\sub", "sub", null);
        verify(command).updatePath(FILE, "dir\\sub\\file");
    }

    @Test
    void renamingADirectoryMovesTheModulesBelowIt() {
        when(query.getChildren(DIR)).thenReturn(List.of(module(SUB, DIR, ModuleType.DIRECTORY, "wrong\\sub", "sub")));
        when(query.getChildren(SUB)).thenReturn(List.of(module(FILE, SUB, ModuleType.FILE, "wrong\\sub\\file", "file")));

        service.update(requester, new UpdateModuleSetModuleRequest(DIR, SET, null, "renamed", null));

        verify(command).update(DIR, null, "renamed", "renamed", null);
        verify(command).updatePath(SUB, "renamed\\sub");
        verify(command).updatePath(FILE, "renamed\\sub\\file");
    }

    @Test
    void doesNotWriteAPathThatIsAlreadyRight() {
        when(query.getChildren(DIR)).thenReturn(List.of(module(SUB, DIR, ModuleType.DIRECTORY, "dir\\sub", "sub")));
        when(query.getChildren(SUB)).thenReturn(List.of());

        service.update(requester, new UpdateModuleSetModuleRequest(DIR, SET, null, "dir", null));

        verify(command, never()).updatePath(any(), anyString());
    }

    @Test
    void doesNotCarryABadStoredNameOverInACopy() {
        when(query.getModule(SOURCE)).thenReturn(module(SOURCE, null, ModuleType.FILE, "a", "..\\..\\escape"));

        assertThrows(IllegalArgumentException.class, () -> service.copyModule(requester,
                new CopyModuleSetModuleRequest(SET, DIR, SOURCE, true)));

        verify(command, never()).create(any(), any(), any(), any(), any(), any(), any());
        verify(command, never()).updateVersionNumAndNamespaceId(any(), any(), any());
    }

    @Test
    void doesNotCarryABadNameOfASubModuleOverInACopy() {
        when(query.getModule(SOURCE)).thenReturn(module(SOURCE, null, ModuleType.DIRECTORY, "src", "src"));
        when(query.getChildren(SOURCE)).thenReturn(List.of(module(FILE, SOURCE, ModuleType.FILE, "src\\x", "a/b")));
        when(command.create(any(), any(), any(), any(), anyString(), anyString(), any())).thenReturn(new ModuleId(BigInteger.TEN));
        when(query.getModule(new ModuleId(BigInteger.TEN))).thenReturn(module(new ModuleId(BigInteger.TEN), DIR, ModuleType.DIRECTORY, "dir\\src", "src"));

        assertThrows(IllegalArgumentException.class, () -> service.copyModule(requester,
                new CopyModuleSetModuleRequest(SET, DIR, SOURCE, true)));
    }

    @Test
    void copiesAnOrdinaryModuleUnderTheRightPath() {
        when(query.getModule(SOURCE)).thenReturn(module(SOURCE, null, ModuleType.FILE, "a", "copy.xsd"));
        when(command.create(any(), any(), any(), any(), anyString(), anyString(), any())).thenReturn(new ModuleId(BigInteger.TEN));

        service.copyModule(requester, new CopyModuleSetModuleRequest(SET, SUB, SOURCE, false));

        verify(command).create(SET, SUB, null, ModuleType.FILE, "dir\\sub\\copy.xsd", "copy.xsd", null);
    }

    @Test
    void copiesASubTreeWithoutReadingTheModulesAgain() {
        ModuleId createdDir = new ModuleId(BigInteger.valueOf(11));
        ModuleId createdFile = new ModuleId(BigInteger.valueOf(12));
        when(query.getModule(SOURCE)).thenReturn(module(SOURCE, null, ModuleType.DIRECTORY, "src", "src"));
        when(query.getChildren(SOURCE)).thenReturn(List.of(module(FILE, SOURCE, ModuleType.DIRECTORY, "src\\in", "in")));
        when(query.getChildren(FILE)).thenReturn(List.of(module(new ModuleId(BigInteger.valueOf(6)), FILE, ModuleType.FILE, "src\\in\\x", "x.xsd")));
        when(command.create(any(), any(), any(), any(), eq("dir\\sub\\src"), anyString(), any())).thenReturn(createdDir);
        when(command.create(any(), any(), any(), any(), eq("dir\\sub\\src\\in"), anyString(), any())).thenReturn(createdFile);

        service.copyModule(requester, new CopyModuleSetModuleRequest(SET, SUB, SOURCE, true));

        verify(command).create(SET, createdDir, null, ModuleType.DIRECTORY, "dir\\sub\\src\\in", "in", null);
        verify(command).create(SET, createdFile, null, ModuleType.FILE, "dir\\sub\\src\\in\\x.xsd", "x.xsd", null);
        // Only the source, the destination and the destination's ancestors are read, not the modules that were created.
        verify(query, never()).getModule(createdDir);
        verify(query, never()).getModule(createdFile);
    }
}
