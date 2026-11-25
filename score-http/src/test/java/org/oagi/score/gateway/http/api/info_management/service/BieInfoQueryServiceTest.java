package org.oagi.score.gateway.http.api.info_management.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.api.bie_management.repository.BieQueryRepository;
import org.oagi.score.gateway.http.api.bie_management.service.BieQueryService;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BieInfoQueryServiceTest {

    @Test
    void asksForOneMoreRecentWorkThanTheHomePageListsToTellThereIsMore() {
        ScoreUser requester =
                new ScoreUser(new UserId(BigInteger.ONE), "me", "Me", null, false, List.of(ScoreRole.END_USER));
        BieQueryRepository bieQuery = mock(BieQueryRepository.class);
        when(bieQuery.getSummaryBieList(any(), any(), any(Boolean.class), any())).thenReturn(List.of());
        RepositoryFactory repositories = mock(RepositoryFactory.class);
        when(repositories.bieQueryRepository(any())).thenReturn(bieQuery);
        ApplicationConfigurationQueryService config = mock(ApplicationConfigurationQueryService.class);
        when(config.isTenantEnabled(any())).thenReturn(false);
        BieQueryService bieQueryService = mock(BieQueryService.class);
        when(bieQueryService.getBieList(any(), any(), any())).thenReturn(new ResultAndCount<>(List.of(), 0));
        BieInfoQueryService service = new BieInfoQueryService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);
        ReflectionTestUtils.setField(service, "configService", config);
        ReflectionTestUtils.setField(service, "bieQueryService", bieQueryService);

        service.getSummaryBieInfo(requester, new LibraryId(BigInteger.ONE), null);

        ArgumentCaptor<PageRequest> page = ArgumentCaptor.forClass(PageRequest.class);
        verify(bieQueryService).getBieList(any(), any(), page.capture());
        assertThat(page.getValue().pageIndex()).isZero();
        assertThat(page.getValue().pageSize()).isEqualTo(101);
    }
}
