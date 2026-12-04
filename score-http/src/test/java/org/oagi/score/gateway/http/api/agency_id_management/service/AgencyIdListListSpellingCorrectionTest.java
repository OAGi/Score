package org.oagi.score.gateway.http.api.agency_id_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.abbreviation_management.service.AbbreviationDictionary;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListListEntryRecord;
import org.oagi.score.gateway.http.api.agency_id_management.repository.AgencyIdListQueryRepository;
import org.oagi.score.gateway.http.api.agency_id_management.repository.criteria.AgencyIdListListFilterCriteria;
import org.oagi.score.gateway.http.api.cc_management.repository.CcQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentWordDictionary;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgencyIdListListSpellingCorrectionTest {

    private final AgencyIdListQueryRepository agencyIdListRepository = mock(AgencyIdListQueryRepository.class);
    private final AgencyIdListQueryService service = new AgencyIdListQueryService();

    /** The name filters that the repository finds something for. */
    private Set<String> found = Set.of();

    @BeforeEach
    void setUp() {
        CcQueryRepository ccRepository = mock(CcQueryRepository.class);
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.agencyIdListQueryRepository(any())).thenReturn(agencyIdListRepository);
        when(repositoryFactory.ccQueryRepository(any())).thenReturn(ccRepository);
        when(repositoryFactory.abbreviationDictionaryOf(any(), nullable(LibraryId.class))).thenReturn(AbbreviationDictionary.EMPTY);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ComponentWordDictionary componentWordDictionary = new ComponentWordDictionary();
        ReflectionTestUtils.setField(componentWordDictionary, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "componentWordDictionary", componentWordDictionary);
        when(ccRepository.getDistinctDenList()).thenReturn(List.of("Lien. Details", "Line. Details"));
        when(agencyIdListRepository.getDistinctAgencyIdListNameList())
                .thenReturn(List.of("clm63055D16B_AgencyIdentification"));
        when(agencyIdListRepository.getAgencyIdListList(any(), any())).thenAnswer(invocation -> {
            AgencyIdListListFilterCriteria criteria = invocation.getArgument(0);
            return new ResultAndCount<AgencyIdListListEntryRecord>(
                    List.of(), criteria.name() != null && found.contains(criteria.name()) ? 1 : 0);
        });
    }

    private String correctedQuery(String name) {
        var criteria = new AgencyIdListListFilterCriteria(
                null, null, name, null, null, null, null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(), null);
        return service.getAgencyIdListListCorrectingSpelling(
                mock(ScoreUser.class), criteria, mock(PageRequest.class)).correctedQuery();
    }

    @Test
    void joinedWordsOfAnAgencyIdListNameAreCorrected() {
        found = Set.of("AgencyIdentification");

        assertEquals("AgencyIdentification", correctedQuery("AgencyIdentifcation"));
    }

    @Test
    void wordThatOnlyAComponentHasIsNotTakenForATypo() {
        found = Set.of("Line");

        assertNull(correctedQuery("Lien"));
    }
}
