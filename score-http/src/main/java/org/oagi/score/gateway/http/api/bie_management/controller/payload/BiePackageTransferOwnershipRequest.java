package org.oagi.score.gateway.http.api.bie_management.controller.payload;

import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;

public record BiePackageTransferOwnershipRequest(BiePackageId biePackageId,
                                                 String targetLoginId,
                                                 Boolean sendNotification) {

    public BiePackageTransferOwnershipRequest withBiePackageId(BiePackageId biePackageId) {
        return new BiePackageTransferOwnershipRequest(biePackageId, this.targetLoginId, this.sendNotification);
    }
}
