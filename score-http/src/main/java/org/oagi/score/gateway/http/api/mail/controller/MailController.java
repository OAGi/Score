package org.oagi.score.gateway.http.api.mail.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.service.BieService;
import org.oagi.score.gateway.http.api.mail.controller.payload.BieOwnershipTransferRequestMail;
import org.oagi.score.gateway.http.api.mail.service.MailService;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Each mail the web application asks the server to send has an endpoint of its own. The server decides who gets it and what
 * links and names it holds, so a caller cannot send a message of its own making in the name of the application.
 */
@RestController
@Tag(name = "Mail - Commands", description = "API for sending the mails of the application")
@RequestMapping("/mail")
public class MailController {

    @Autowired
    private MailService mailService;

    @Autowired
    private BieService bieService;

    @Autowired
    private SessionService sessionService;

    /** Asks the current owner of a BIE to transfer it to the requester. */
    @PostMapping(value = "/bie-ownership-transfer-request")
    public ResponseEntity<Void> requestBieOwnershipTransfer(
            @AuthenticationPrincipal AuthenticatedPrincipal requester,
            @RequestBody BieOwnershipTransferRequestMail request) {

        ScoreUser requesterUser = sessionService.asScoreUser(requester);
        TopLevelAsbiepSummaryRecord bie = bieService.getTopLevelAsbiepSummary(requesterUser, request.topLevelAsbiepId());
        ScoreUser owner = sessionService.getScoreUserByUserId(bie.owner().userId());
        if (owner == null) {
            throw new IllegalArgumentException("Not found an owner of the BIE.");
        }
        if (owner.userId().equals(requesterUser.userId())) {
            throw new IllegalArgumentException("The BIE is already owned by the requester.");
        }

        mailService.sendBieOwnershipTransferRequest(requesterUser, owner, bie.topLevelAsbiepId(), bie.den());
        return ResponseEntity.accepted().build();
    }

    /** Sends a mail to the administrator who asks for it, to see that the mail settings work. */
    @PostMapping(value = "/test")
    public ResponseEntity<Void> sendTestMail(@AuthenticationPrincipal AuthenticatedPrincipal requester) {
        ScoreUser requesterUser = sessionService.asScoreUser(requester);
        if (!requesterUser.isAdministrator()) {
            throw new AccessControlException(requesterUser);
        }

        mailService.sendTestMail(requesterUser);
        return ResponseEntity.accepted().build();
    }
}
