package org.oagi.score.gateway.http.api.tenant_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.cc_management.repository.CcQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentWordDictionary;
import org.oagi.score.gateway.http.api.tenant_management.controller.payload.TenantListRequest;
import org.oagi.score.gateway.http.api.tenant_management.model.Tenant;
import org.oagi.score.gateway.http.api.tenant_management.repository.TenantQueryRepository;
import org.oagi.score.gateway.http.common.model.PageResponse;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A list of other things than components, which is asked for with a request that the search changes. */
class TenantListSpellingCorrectionTest {

    private final TenantQueryRepository tenantRepository = mock(TenantQueryRepository.class);
    private final TenantQueryService service = new TenantQueryService();

    /** The name filters that the repository finds something for. */
    private Set<String> found = Set.of();
    /** The name filters that the list was asked for. */
    private final List<String> searched = new ArrayList<>();

    @BeforeEach
    void setUp() {
        CcQueryRepository ccRepository = mock(CcQueryRepository.class);
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.tenantQueryRepository(any())).thenReturn(tenantRepository);
        when(repositoryFactory.ccQueryRepository(any())).thenReturn(ccRepository);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ComponentWordDictionary componentWordDictionary = new ComponentWordDictionary();
        ReflectionTestUtils.setField(componentWordDictionary, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "componentWordDictionary", componentWordDictionary);
        when(ccRepository.getDistinctDenList()).thenReturn(List.of("Lien. Details", "Shipment. Details"));
        when(tenantRepository.getDistinctTenantNameList()).thenReturn(List.of("Procurement Line"));
        when(tenantRepository.getAllTenantsRole(any())).thenAnswer(invocation -> {
            String name = ((TenantListRequest) invocation.getArgument(0)).getName();
            searched.add(name);
            PageResponse<Tenant> page = new PageResponse<>();
            page.setList(List.of());
            page.setLength(name != null && found.contains(Objects.requireNonNull(name)) ? 1 : 0);
            return page;
        });
    }

    private String correctedQuery(String name) {
        TenantListRequest request = new TenantListRequest();
        request.setName(name);
        return service.getAllTenantRolesCorrectingSpelling(mock(ScoreUser.class), request).correctedQuery();
    }

    @Test
    void typoOfAWordOfATenantNameIsCorrected() {
        found = Set.of("Procurement");

        assertEquals("Procurement", correctedQuery("Porcurement"));
        assertEquals(List.of("Porcurement", "Procurement"), searched);
    }

    @Test
    void wordThatOnlyAComponentHasIsNotTakenForATypo() {
        assertNull(correctedQuery("Lien"));
        assertEquals(List.of("Lien"), searched);
    }

    @Test
    void wordIsNotCorrectedToAWordThatOnlyAComponentHas() {
        assertNull(correctedQuery("Shipmnet"));
        assertEquals(List.of("Shipmnet"), searched);
    }
}
