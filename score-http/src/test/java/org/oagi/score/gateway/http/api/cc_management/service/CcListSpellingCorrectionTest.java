package org.oagi.score.gateway.http.api.cc_management.service;

import org.oagi.score.gateway.http.api.abbreviation_management.service.AbbreviationDictionary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.cc_management.model.CcListEntryRecord;
import org.oagi.score.gateway.http.api.cc_management.repository.CcQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.criteria.CcListFilterCriteria;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.*;

class CcListSpellingCorrectionTest {

    private final CcQueryRepository repository = mock(CcQueryRepository.class);
    private final CcQueryService service = new CcQueryService();
    private final ScoreUser requester = mock(ScoreUser.class);
    private final PageRequest pageRequest = mock(PageRequest.class);

    /** The search terms that the repository finds something for. */
    private Set<String> found = Set.of();

    @BeforeEach
    void setUp() {
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.ccQueryRepository(any())).thenReturn(repository);
        when(repositoryFactory.abbreviationDictionaryOf(any(), nullable(ReleaseId.class))).thenReturn(AbbreviationDictionary.EMPTY);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        when(repository.getDistinctDenList()).thenReturn(List.of("Party. Details", "Party. Details", "Part. Details"));
        when(repository.getCcList(any(), any())).thenAnswer(invocation -> {
            CcListFilterCriteria criteria = invocation.getArgument(0);
            return new ResultAndCount<CcListEntryRecord>(List.of(), criteria.searchTerm() != null && found.contains(criteria.searchTerm()) ? 1 : 0);
        });
    }

    private static CcListFilterCriteria.Builder criteria() {
        return CcListFilterCriteria.builder(new ReleaseId(BigInteger.ONE));
    }

    private String correctedQuery(CcListFilterCriteria criteria) {
        return service.getCcListCorrectingSpelling(requester, criteria, pageRequest).correctedQuery();
    }

    @Test
    void searchThatFindsSomethingIsNotCorrected() {
        found = Set.of("Pary", "Party");

        assertNull(correctedQuery(criteria().den("Pary").build()));
        verify(repository, never()).getDistinctDenList();
    }

    @Test
    void theNextSuggestionIsTriedWhenOneFindsNothing() {
        found = Set.of("Part");

        var result = service.getCcListCorrectingSpelling(requester, criteria().den("Pary").build(), pageRequest);

        assertEquals("Part", result.correctedQuery());
        assertEquals(1, result.result().count());
    }

    @Test
    void theResultOfTheRequestedTermIsKeptWhenNoSuggestionFindsAnything() {
        assertNull(correctedQuery(criteria().den("Pary").build()));
    }

    @Test
    void nameSearchIsCorrectedAsTheNameFilter() {
        found = Set.of("Party");

        assertEquals("Party", correctedQuery(criteria().name("Pary").build()));
    }

    @Test
    void aiSearchAndSearchWithoutATermAreNotCorrected() {
        assertNull(correctedQuery(criteria().den("AI: pary").build()));
        assertNull(correctedQuery(criteria().build()));
        verify(repository, never()).getDistinctDenList();
    }

    @Test
    void theDictionaryIsReadOnce() {
        found = Set.of("Party");

        correctedQuery(criteria().den("Pary").build());
        correctedQuery(criteria().den("Pary").build());

        verify(repository, times(1)).getDistinctDenList();
    }
}
