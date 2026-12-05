package org.oagi.score.gateway.http.api.mail.controller.payload;

import java.math.BigInteger;

/**
 * What the server stored of an ownership transfer request when it sent the mail. The page of the link shows this and nothing
 * the link says.
 *
 * @param status      {@code PENDING} while the owner can answer, {@code ANSWERED} once the request was accepted, and
 *                    {@code OWNER_CHANGED} when the subject has another owner now
 * @param subjectType one of {@code BIE}, {@code BIE_PACKAGE}, {@code ACC}, {@code ASCCP}, {@code BCCP} and {@code DT}
 * @param subjectId   the ID of the BIE or the BIE Package, or the manifest ID of the core component
 */
public record OwnershipTransferRequestDetail(String status, String subjectType, BigInteger subjectId,
                                             String requesterLoginId, String ownerLoginId) {
}
