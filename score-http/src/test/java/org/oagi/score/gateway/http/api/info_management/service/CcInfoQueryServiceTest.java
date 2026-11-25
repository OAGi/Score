package org.oagi.score.gateway.http.api.info_management.service;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.repository.CcQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.service.CcListService;
import org.oagi.score.gateway.http.api.info_management.model.SummaryCcExtCount;
import org.oagi.score.gateway.http.api.info_management.model.SummaryCcExtInfoRecord;
import org.oagi.score.gateway.http.api.cc_management.service.CcQueryService;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.release_management.repository.ReleaseQueryRepository;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.mockito.ArgumentCaptor;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CcInfoQueryServiceTest {

    private SummaryCcExtCount count(String ownerLoginId, CcState state, int count) {
        return new SummaryCcExtCount(
                new ReleaseId(BigInteger.TEN), "10.13", ownerLoginId, state, count);
    }

    @Test
    void countsOnlyTheRequestersUserExtensionsAsMine() {
        ScoreUser requester =
                new ScoreUser(new UserId(BigInteger.ONE), "me", "Me", null, false, List.of(ScoreRole.END_USER));
        CcQueryRepository ccQuery = mock(CcQueryRepository.class);
        when(ccQuery.getSummaryCcExtCounts(any())).thenReturn(List.of(
                count("me", CcState.WIP, 1), count("other", CcState.WIP, 2), count("other", CcState.Production, 1)));
        RepositoryFactory repositories = mock(RepositoryFactory.class);
        when(repositories.ccQueryRepository(any())).thenReturn(ccQuery);
        CcListService ccListService = mock(CcListService.class);
        when(ccListService.getMyExtensionsUnusedInBIEs(any(), any())).thenReturn(List.of());
        CcInfoQueryService service = new CcInfoQueryService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);
        ReflectionTestUtils.setField(service, "ccListService", ccListService);

        SummaryCcExtInfoRecord info = service.getSummaryCcExtInfo(requester, null, null);

        assertThat(info.numberOfMyCcExtByStates()).isEqualTo(Map.of(CcState.WIP, 1));
        assertThat(info.numberOfTotalCcExtByStates()).isEqualTo(Map.of(CcState.WIP, 3, CcState.Production, 1));
    }

    @Test
    void asksForOneMoreRecentWorkThanTheHomePageListsToTellThereIsMore() {
        ScoreUser requester =
                new ScoreUser(new UserId(BigInteger.ONE), "me", "Me", null, false, List.of(ScoreRole.END_USER));
        CcQueryRepository ccQuery = mock(CcQueryRepository.class);
        when(ccQuery.getSummaryCcList(any())).thenReturn(List.of());
        ReleaseQueryRepository releaseQuery = mock(ReleaseQueryRepository.class);
        when(releaseQuery.getReleaseSummary(any(LibraryId.class), eq("Working")))
                .thenReturn(new ReleaseSummaryRecord(new ReleaseId(BigInteger.TEN), null, "Working", null));
        RepositoryFactory repositories = mock(RepositoryFactory.class);
        when(repositories.ccQueryRepository(any())).thenReturn(ccQuery);
        when(repositories.releaseQueryRepository(any())).thenReturn(releaseQuery);
        CcQueryService ccQueryService = mock(CcQueryService.class);
        when(ccQueryService.getCcList(any(), any(), any())).thenReturn(new ResultAndCount<>(List.of(), 0));
        CcInfoQueryService service = new CcInfoQueryService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);
        ReflectionTestUtils.setField(service, "ccQueryService", ccQueryService);

        service.getSummaryCcInfo(requester, new LibraryId(BigInteger.ONE));

        ArgumentCaptor<PageRequest> page = ArgumentCaptor.forClass(PageRequest.class);
        verify(ccQueryService).getCcList(any(), any(), page.capture());
        assertThat(page.getValue().pageIndex()).isZero();
        assertThat(page.getValue().pageSize()).isEqualTo(101);
    }
}
