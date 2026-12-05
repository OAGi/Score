package org.oagi.score.gateway.http.api.bie_management.model.bie_search;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigInteger;

/**
 * The place of a BIE that a predicate holds for.
 *
 * @param table                 the table of the row that holds the text
 * @param hashPath              the hash path of the row, unique in its owning BIE
 * @param path                  the path of the row (what the hash path is made from), which lets a client find the place
 *                              without having loaded it; null for a row that has none
 * @param ownerTopLevelAsbiepId the top-level ASBIEP that owns the row (the searched BIE or a BIE it reuses); may be null
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record BieSearchNodeKey(BieSearchTable table, String hashPath, String path, BigInteger ownerTopLevelAsbiepId) {
    public BieSearchNodeKey(BieSearchTable table, String hashPath, String path) {
        this(table, hashPath, path, null);
    }
}
