package org.oagi.score.gateway.http.api.mail.controller.payload;

import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;

/** The BIE Package whose owner is asked to transfer it. Everything else in the mail is the server's. */
public record BiePackageOwnershipTransferRequestMail(BiePackageId biePackageId) {
}
