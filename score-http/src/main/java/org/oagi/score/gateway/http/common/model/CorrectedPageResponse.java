package org.oagi.score.gateway.http.common.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * A page of a search that may have corrected the spelling of what was searched for.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CorrectedPageResponse<T> extends PageResponse<T> {

    /**
     * What the list was searched for in place of the requested search, which found nothing; absent when the list is
     * of the requested search.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String correctedQuery;

    public static <T> CorrectedPageResponse<T> of(SpellingCorrectedResult<T> searchResult, PageRequest pageRequest) {
        CorrectedPageResponse<T> response = new CorrectedPageResponse<>();
        response.setList(searchResult.result().result());
        response.setPage(pageRequest.pageIndex());
        response.setSize(pageRequest.pageSize());
        response.setLength(searchResult.result().count());
        response.setCorrectedQuery(searchResult.correctedQuery());
        return response;
    }

}
