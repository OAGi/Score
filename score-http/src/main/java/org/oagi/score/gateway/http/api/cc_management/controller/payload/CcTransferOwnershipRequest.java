package org.oagi.score.gateway.http.api.cc_management.controller.payload;

/**
 * @param sendNotification whether to tell the new owner by e-mail, as a best effort, once the core component is
 *                         transferred; no e-mail is sent when it is absent
 */
public record CcTransferOwnershipRequest(String targetLoginId, Boolean sendNotification) {

    public CcTransferOwnershipRequest(String targetLoginId) {
        this(targetLoginId, null);
    }
}
