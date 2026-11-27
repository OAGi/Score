package org.oagi.score.gateway.http.api.mail.controller.payload;

import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;

/** The BIE whose owner is asked to transfer it. Everything else in the mail is the server's. */
public record BieOwnershipTransferRequestMail(TopLevelAsbiepId topLevelAsbiepId) {
}
