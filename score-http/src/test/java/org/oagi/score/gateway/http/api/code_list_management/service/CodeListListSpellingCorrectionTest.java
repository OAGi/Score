package org.oagi.score.gateway.http.api.code_list_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.abbreviation_management.service.AbbreviationDictionary;
import org.oagi.score.gateway.http.api.cc_management.repository.CcQueryRepository;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentWordDictionary;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListListEntryRecord;
import org.oagi.score.gateway.http.api.code_list_management.repository.CodeListQueryRepository;
import org.oagi.score.gateway.http.api.code_list_management.repository.criteria.CodeListListFilterCriteria;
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

class CodeListListSpellingCorrectionTest {

    private final CodeListQueryRepository codeListRepository = mock(CodeListQueryRepository.class);
    private final CodeListQueryService service = new CodeListQueryService();

    /** The name filters that the repository finds something for. */
    private Set<String> found = Set.of();

    @BeforeEach
    void setUp() {
        CcQueryRepository ccRepository = mock(CcQueryRepository.class);
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.codeListQueryRepository(any())).thenReturn(codeListRepository);
        when(repositoryFactory.ccQueryRepository(any())).thenReturn(ccRepository);
        when(repositoryFactory.abbreviationDictionaryOf(any(), nullable(LibraryId.class))).thenReturn(AbbreviationDictionary.EMPTY);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ComponentWordDictionary componentWordDictionary = new ComponentWordDictionary();
        ReflectionTestUtils.setField(componentWordDictionary, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "componentWordDictionary", componentWordDictionary);
        when(ccRepository.getDistinctDenList()).thenReturn(List.of("Lien. Details", "Line. Details"));
        when(codeListRepository.getDistinctCodeListNameList()).thenReturn(List.of("oacl_CurrencyCode"));
        when(codeListRepository.getCodeListList(any(), any())).thenAnswer(invocation -> {
            CodeListListFilterCriteria criteria = invocation.getArgument(0);
            return new ResultAndCount<CodeListListEntryRecord>(
                    List.of(), criteria.name() != null && found.contains(criteria.name()) ? 1 : 0);
        });
    }

    private String correctedQuery(String name) {
        var criteria = new CodeListListFilterCriteria(
                null, null, name, null, null, null, null, null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(), null);
        return service.getCodeListListCorrectingSpelling(mock(ScoreUser.class), criteria, mock(PageRequest.class))
                .correctedQuery();
    }

    @Test
    void joinedWordsOfACodeListNameAreCorrected() {
        found = Set.of("CurrencyCode");

        assertEquals("CurrencyCode", correctedQuery("CurencyCode"));
    }

    @Test
    void wordThatOnlyAComponentHasIsNotTakenForATypo() {
        found = Set.of("Line");

        assertNull(correctedQuery("Lien"));
    }
}
