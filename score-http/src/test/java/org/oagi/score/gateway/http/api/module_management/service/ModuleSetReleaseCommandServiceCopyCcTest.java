package org.oagi.score.gateway.http.api.module_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.module_management.controller.payload.CreateModuleSetReleaseRequest;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSetId;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSetReleaseId;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSummaryRecord;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleManifestCommandRepository;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleQueryRepository;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleSetReleaseCommandRepository;
import org.oagi.score.gateway.http.api.module_management.repository.ModuleSetReleaseQueryRepository;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Copying the CC assignment of a Module Set Release needs each module path of it in the Module Set. */
class ModuleSetReleaseCommandServiceCopyCcTest {

    private final ModuleSetReleaseCommandService service = new ModuleSetReleaseCommandService();
    private final ModuleSetReleaseCommandRepository command = mock(ModuleSetReleaseCommandRepository.class);
    private final ModuleSetReleaseQueryRepository query = mock(ModuleSetReleaseQueryRepository.class);
    private final ModuleManifestCommandRepository manifests = mock(ModuleManifestCommandRepository.class);
    private final ModuleQueryRepository modules = mock(ModuleQueryRepository.class);
    private final ScoreUser developer =
            new ScoreUser(new UserId(BigInteger.ONE), "dev", "Developer", null, false, List.of(ScoreRole.DEVELOPER));
    private final ModuleSetId moduleSetId = new ModuleSetId(BigInteger.ONE);
    private final ReleaseId releaseId = new ReleaseId(BigInteger.TWO);
    private final ModuleSetReleaseId baseId = new ModuleSetReleaseId(BigInteger.TEN);

    @BeforeEach
    void setUp() {
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.moduleSetReleaseCommandRepository(any())).thenReturn(command);
        when(repositoryFactory.moduleSetReleaseQueryRepository(any())).thenReturn(query);
        when(repositoryFactory.moduleManifestCommandRepository(any())).thenReturn(manifests);
        when(repositoryFactory.moduleQueryRepository(any())).thenReturn(modules);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        when(command.create(any(), any(), any(), any(), anyBoolean()))
                .thenReturn(new ModuleSetReleaseId(BigInteger.valueOf(20)));
    }

    private CreateModuleSetReleaseRequest request(ModuleSetReleaseId base, boolean isDefault) {
        return new CreateModuleSetReleaseRequest(moduleSetId, releaseId, base, "Name", null, isDefault);
    }

    private void moduleSetHas(String... paths) {
        List<ModuleSummaryRecord> records = new ArrayList<>();
        for (String path : paths) {
            ModuleSummaryRecord record = mock(ModuleSummaryRecord.class);
            when(record.path()).thenReturn(path);
            records.add(record);
        }
        when(modules.getModuleSummaryList(moduleSetId)).thenReturn(records);
    }

    @Test
    void refusesAndNamesThePathsTheModuleSetLacks() {
        moduleSetHas("Model", "Model/Platform", "Model/Platform/Common.xsd");
        when(manifests.getModulePathsToCopy(baseId, releaseId))
                .thenReturn(List.of("Model/Platform/Common.xsd", "Model/Platform/Gone.xsd", "Model/Other/Gone2.xsd"));

        assertThatThrownBy(() -> service.create(developer, request(baseId, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not have 2 of the module paths")
                .hasMessageContaining("Model/Platform/Gone.xsd, Model/Other/Gone2.xsd")
                .hasMessageNotContaining("Common.xsd");
        // nothing is created, and the default flag of another Module Set Release is left as it is
        verify(command, never()).create(any(), any(), any(), any(), anyBoolean());
        verify(command, never()).disableDefaultFlag(any());
        verify(command, never()).copyModuleCcManifest(any(), any());
    }

    @Test
    void namesTheFirstTenAndCountsTheRest() {
        moduleSetHas("Model");
        List<String> paths = new ArrayList<>();
        for (int i = 1; i <= 13; i++) {
            paths.add("Model/F" + String.format("%02d", i) + ".xsd");
        }
        when(manifests.getModulePathsToCopy(baseId, releaseId)).thenReturn(paths);

        assertThatThrownBy(() -> service.create(developer, request(baseId, false)))
                .hasMessageContaining("does not have 13 of the module paths")
                .hasMessageContaining("Model/F10.xsd and 3 more")
                .hasMessageNotContaining("Model/F11.xsd");
    }

    @Test
    void refusesWhenTheModuleSetHasNoModuleAtAll() {
        moduleSetHas();
        when(manifests.getModulePathsToCopy(baseId, releaseId)).thenReturn(List.of("Model/A.xsd"));

        assertThatThrownBy(() -> service.create(developer, request(baseId, false)))
                .hasMessageContaining("does not have 1 of the module paths");
    }

    @Test
    void copiesWhenTheModuleSetHasEveryPath() {
        moduleSetHas("Model", "Model/A.xsd", "Model/B.xsd", "Model/Extra.xsd");
        when(manifests.getModulePathsToCopy(baseId, releaseId)).thenReturn(List.of("Model/A.xsd", "Model/B.xsd"));

        ModuleSetReleaseId created = service.create(developer, request(baseId, true));

        assertThat(created).isEqualTo(new ModuleSetReleaseId(BigInteger.valueOf(20)));
        verify(command).disableDefaultFlag(releaseId);
        verify(command).copyModuleCcManifest(created, baseId);
    }

    @Test
    void copiesWhenThereIsNothingToCopy() {
        moduleSetHas();
        when(manifests.getModulePathsToCopy(baseId, releaseId)).thenReturn(List.of());

        service.create(developer, request(baseId, false));

        verify(command).copyModuleCcManifest(any(), eq(baseId));
    }

    @Test
    void looksAtNoPathWhenTheAssignmentIsNotCopied() {
        service.create(developer, request(null, false));

        verifyNoInteractions(manifests);
        verify(command, never()).copyModuleCcManifest(any(), any());
        verify(command).create(any(), any(), any(), any(), anyBoolean());
    }
}
