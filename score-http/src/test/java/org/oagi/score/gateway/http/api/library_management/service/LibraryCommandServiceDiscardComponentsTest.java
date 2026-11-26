package org.oagi.score.gateway.http.api.library_management.service;

import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.library_management.repository.LibraryQueryRepository;
import org.oagi.score.gateway.http.api.library_management.repository.jooq.JooqLibraryQueryRepository;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseState;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.release_management.repository.ReleaseQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LibraryCommandServiceDiscardComponentsTest {

    private final LibraryId libraryId = new LibraryId(BigInteger.ONE);
    private final ReleaseId workingReleaseId = new ReleaseId(BigInteger.TWO);
    private final ScoreUser requester =
            new ScoreUser(new UserId(BigInteger.ONE), "admin", "Admin", null, false, List.of(ScoreRole.ADMINISTRATOR));

    @Test
    void refusesBeforeDeletingAnythingAndTellsWhatRemains() {
        RepositoryFactory repositories = mock(RepositoryFactory.class);
        LibraryQueryRepository libraryQuery = mock(LibraryQueryRepository.class);
        ReleaseQueryRepository releaseQuery = mock(ReleaseQueryRepository.class);
        when(repositories.libraryQueryRepository(any())).thenReturn(libraryQuery);
        when(repositories.releaseQueryRepository(any())).thenReturn(releaseQuery);
        when(libraryQuery.exists(libraryId)).thenReturn(true);
        when(releaseQuery.getReleaseSummaryList(libraryId)).thenReturn(List.of(
                new ReleaseSummaryRecord(workingReleaseId, libraryId, "Working", ReleaseState.Published)));
        Map<String, Integer> components = new LinkedHashMap<>();
        components.put("ACC", 2);
        components.put("Code List", 1);
        when(libraryQuery.countComponents(workingReleaseId)).thenReturn(components);
        LibraryCommandService service = new LibraryCommandService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);

        String expected = "still has 2 ACCs, 1 Code List. They have to be purged first";
        assertThatThrownBy(() -> service.discard(requester, libraryId)).hasMessageContaining(expected);
        assertThat(service.checkDiscard(requester, libraryId).toString()).contains(expected);

        verify(repositories, never()).libraryCommandRepository(any());
        verify(repositories, never()).ccCommandRepository(any());
        verify(repositories, never()).moduleSetReleaseCommandRepository(any());
    }

    @Test
    void countsEveryKindOfComponentInAnyStateButNoXbt() {
        List<String> statements = new ArrayList<>();
        var count = DSL.field("count", Integer.class);
        var repository = new JooqLibraryQueryRepository(DSL.using(new MockConnection(context -> {
            statements.add(context.sql().toLowerCase(Locale.ROOT).replace("`", ""));
            var create = DSL.using(SQLDialect.MYSQL);
            var result = create.newResult(count);
            result.add(create.newRecord(count).values(1));
            return new MockResult[]{new MockResult(1, result)};
        }), SQLDialect.MYSQL), requester, mock(RepositoryFactory.class, RETURNS_DEEP_STUBS));

        Map<String, Integer> counts = repository.countComponents(workingReleaseId);

        assertThat(counts).containsOnlyKeys("ACC", "ASCCP", "BCCP", "Data Type", "Code List", "Agency ID List");
        assertThat(statements).hasSize(6).noneMatch(sql -> sql.contains("xbt") || sql.contains("state"));
    }
}
