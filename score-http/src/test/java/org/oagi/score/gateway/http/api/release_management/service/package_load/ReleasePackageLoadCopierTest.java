package org.oagi.score.gateway.http.api.release_management.service.package_load;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.release_management.model.package_info.Info;
import org.oagi.score.gateway.http.api.release_management.repository.ReleasePackageLoadCommandRepository;
import org.oagi.score.gateway.http.api.release_management.repository.ReleasePackageLoadQueryRepository;
import org.oagi.score.gateway.http.api.release_management.repository.ReleasePackageLoadRepositories;
import org.oagi.score.gateway.http.api.release_management.service.package_load.format.CopyKind;
import org.oagi.score.gateway.http.api.release_management.service.package_load.format.CopyStep;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReleasePackageLoadCopierTest {

    @Test
    void renumbersNonForeignKeyUserColumnsWhenEndUserAccountsAreRelocated() {
        ReleasePackageLoadRepositories repositories = mock(ReleasePackageLoadRepositories.class);
        ReleasePackageLoadCommandRepository command = mock(ReleasePackageLoadCommandRepository.class);
        ReleasePackageLoadQueryRepository query = mock(ReleasePackageLoadQueryRepository.class);
        when(repositories.command()).thenReturn(command);
        when(repositories.query()).thenReturn(query);

        long delta = 100_000_000L;
        BigInteger limit = BigInteger.valueOf(delta);
        when(query.idsBetween(eq("oagi"), eq("app_user"), eq("app_user_id"), eq(BigInteger.ONE), eq(limit), eq(true)))
                .thenReturn(List.of(BigInteger.valueOf(5)));
        when(query.maxId(anyString(), eq("app_user"), eq("app_user_id")))
                .thenReturn(Optional.of(BigInteger.valueOf(delta + 2)));
        when(query.columnsReferencing(eq("oagi"), eq("app_user"), eq("app_user_id")))
                .thenReturn(List.of());
        when(query.idsBetween(eq("oagi"), eq("business_term"), anyString(), any(), any(), anyBoolean()))
                .thenReturn(List.of());

        List<CopyStep> steps = List.of(
                new CopyStep("app_user", CopyKind.FROM_DELTA, "app_user_id", BigInteger.TWO),
                new CopyStep("business_term", CopyKind.ALL, null, null),
                new CopyStep("bie_package_top_level_asbiep", CopyKind.ALL, null, null),
                new CopyStep("oas_resource_tag", CopyKind.ALL, null, null),
                new CopyStep("asbie_bizterm", CopyKind.ALL, null, null)
        );

        ReleasePackageLoadCopier copier = new ReleasePackageLoadCopier(repositories);
        copier.copy("oagi", "oagi_load_1", steps, delta, new Info(), msg -> {});

        verify(command).copyRecordsRenumbered(eq("oagi"), eq("oagi_load_1"), eq("business_term"), eq(null),
                eq(Map.of("created_by", "app_user", "last_updated_by", "app_user")));
        verify(command).copyRecordsRenumbered(eq("oagi"), eq("oagi_load_1"), eq("bie_package_top_level_asbiep"), eq(null),
                eq(Map.of("created_by", "app_user")));
        verify(command).copyRecordsRenumbered(eq("oagi"), eq("oagi_load_1"), eq("oas_resource_tag"), eq(null),
                eq(Map.of("created_by", "app_user", "last_updated_by", "app_user")));
        verify(command).copyRecordsRenumbered(eq("oagi"), eq("oagi_load_1"), eq("asbie_bizterm"), eq(null),
                eq(Map.of("created_by", "app_user", "last_updated_by", "app_user")));
    }
}
