package org.oagi.score.gateway.http.api.cc_management.model;

import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.library_management.model.LibrarySummaryRecord;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;

import java.math.BigInteger;

/**
 * What a mail about the ownership of a core component says of it, whichever of the four types it is.
 *
 * @param type one of {@code ACC}, {@code ASCCP}, {@code BCCP} and {@code DT}
 */
public record CcOwnershipSubject(String type, BigInteger manifestId, String den, LibrarySummaryRecord library,
                                 ReleaseSummaryRecord release, UserSummaryRecord owner, CcState state) {

    /** The path of the page of the core component in the web application. */
    public String webPath() {
        return "DT".equals(type) ? "/data_type/" + manifestId : "/core_component/" + type.toLowerCase() + "/" + manifestId;
    }
}
