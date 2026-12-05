package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.cc_management.repository.CcQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The suggestions for a search of rows that the browser has, such as the values of a code list. */
class BrowserRowsSpellingSuggestionTest {

    private final CcQueryService service = new CcQueryService();

    @BeforeEach
    void setUp() {
        CcQueryRepository ccRepository = mock(CcQueryRepository.class);
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.ccQueryRepository(any())).thenReturn(ccRepository);
        when(ccRepository.getDistinctDenList()).thenReturn(List.of("Lien. Details"));
        ComponentWordDictionary componentWordDictionary = new ComponentWordDictionary();
        ReflectionTestUtils.setField(componentWordDictionary, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "componentWordDictionary", componentWordDictionary);
    }

    private List<String> suggest(String query, List<String> names) {
        return service.getSpellingSuggestions(mock(ScoreUser.class), query, names);
    }

    @Test
    void typoIsCorrectedToAWordOfTheRows() {
        assertEquals(List.of("Dollar"), suggest("Dolar", List.of("US Dollar", "Euro")));
    }

    @Test
    void wordOfAComponentIsKept() {
        assertEquals(List.of(), suggest("Lien", List.of("Line")));
    }

    @Test
    void nothingToSearchOrToCorrectToGivesNoSuggestion() {
        assertEquals(List.of(), suggest("  ", List.of("Euro")));
        assertEquals(List.of(), suggest(null, List.of("Euro")));
        assertEquals(List.of(), suggest("Dolar", null));
        assertEquals(List.of(), suggest("Dolar", List.of()));
    }
}
