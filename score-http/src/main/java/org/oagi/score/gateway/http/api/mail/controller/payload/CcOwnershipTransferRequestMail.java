package org.oagi.score.gateway.http.api.mail.controller.payload;

import java.math.BigInteger;

/**
 * The core component whose owner is asked to transfer it. Everything else in the mail is the server's.
 *
 * @param ccType one of {@code ACC}, {@code ASCCP}, {@code BCCP} and {@code DT}
 */
public record CcOwnershipTransferRequestMail(String ccType, BigInteger manifestId) {
}
