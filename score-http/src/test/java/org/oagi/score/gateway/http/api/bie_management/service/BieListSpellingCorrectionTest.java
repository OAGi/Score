package org.oagi.score.gateway.http.api.bie_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.abbreviation_management.service.AbbreviationDictionary;
import org.oagi.score.gateway.http.api.bie_management.model.BieListEntryRecord;
import org.oagi.score.gateway.http.api.bie_management.repository.BieQueryRepository;
import org.oagi.score.gateway.http.api.bie_management.repository.criteria.BieListFilterCriteria;
import org.oagi.score.gateway.http.api.cc_management.repository.CcQueryRepository;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BieListSpellingCorrectionTest {

    private final BieQueryRepository bieRepository = mock(BieQueryRepository.class);
    private final BieQueryService service = new BieQueryService();

    /** The DEN filters that the repository finds something for. */
    private Set<String> found = Set.of();

    @BeforeEach
    void setUp() {
        CcQueryRepository ccRepository = mock(CcQueryRepository.class);
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.bieQueryRepository(any())).thenReturn(bieRepository);
        when(repositoryFactory.ccQueryRepository(any())).thenReturn(ccRepository);
        when(repositoryFactory.abbreviationDictionaryOf(any(), nullable(LibraryId.class))).thenReturn(AbbreviationDictionary.EMPTY);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        when(ccRepository.getDistinctDenList()).thenReturn(List.of("Lien. Details", "Purchase Order Line. Details"));
        when(bieRepository.getDistinctDisplayNameList()).thenReturn(List.of("Supplier Quote"));
        when(bieRepository.getBieList(any(), any())).thenAnswer(invocation -> {
            BieListFilterCriteria criteria = invocation.getArgument(0);
            return new ResultAndCount<BieListEntryRecord>(
                    List.of(), criteria.den() != null && found.contains(criteria.den()) ? 1 : 0);
        });
    }

    private String correctedQuery(String den) {
        var criteria = BieListFilterCriteria.builder(new LibraryId(BigInteger.ONE), Collections.emptySet())
                .den(den).build();
        return service.getBieListCorrectingSpelling(mock(ScoreUser.class), criteria, mock(PageRequest.class))
                .correctedQuery();
    }

    @Test
    void wordsOfDisplayNamesAndOfComponentsAreSuggested() {
        found = Set.of("Supplier", "Purchase");

        assertEquals("Supplier", correctedQuery("Suplier"));
        assertEquals("Purchase", correctedQuery("Purchse"));
    }

    @Test
    void wordThatOnlyAComponentHasIsNotTakenForATypo() {
        found = Set.of("Line");

        assertNull(correctedQuery("Lien"));
    }
}
