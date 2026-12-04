package org.oagi.score.gateway.http.api.mail.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.api.bie_management.service.BieService;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.service.BiePackageCommandService;
import org.oagi.score.gateway.http.api.bie_management.service.BiePackageQueryService;
import org.oagi.score.gateway.http.api.cc_management.model.CcOwnershipSubject;
import org.oagi.score.gateway.http.api.cc_management.service.CcCommandService;
import org.oagi.score.gateway.http.api.cc_management.service.CcQueryService;
import org.oagi.score.gateway.http.api.mail.controller.payload.BieOwnershipTransferRequestMail;
import org.oagi.score.gateway.http.api.mail.controller.payload.BiePackageOwnershipTransferRequestMail;
import org.oagi.score.gateway.http.api.mail.controller.payload.CcOwnershipTransferRequestMail;
import org.oagi.score.gateway.http.api.mail.controller.payload.OwnershipTransferRequestDetail;
import org.oagi.score.gateway.http.api.mail.controller.payload.OwnershipTransferRequestSubject;
import org.oagi.score.gateway.http.api.mail.service.MailService;
import org.oagi.score.gateway.http.api.message_management.service.MessageCommandService;
import org.oagi.score.gateway.http.api.mail.service.OwnershipTransferRequestStore;
import org.oagi.score.gateway.http.api.mail.service.OwnershipTransferRequestStore.Request;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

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
    private BiePackageQueryService biePackageQueryService;

    @Autowired
    private CcQueryService ccQueryService;

    @Autowired
    private BiePackageCommandService biePackageCommandService;

    @Autowired
    private CcCommandService ccCommandService;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private OwnershipTransferRequestStore transferRequests;

    @Autowired
    private MessageCommandService messageCommandService;

    /** Asks the current owner of a BIE to transfer it to the requester. */
    @PostMapping(value = "/bie-ownership-transfer-request")
    public ResponseEntity<Void> requestBieOwnershipTransfer(
            @AuthenticationPrincipal AuthenticatedPrincipal requester,
            @RequestBody BieOwnershipTransferRequestMail request) {

        ScoreUser requesterUser = sessionService.asScoreUser(requester);
        TopLevelAsbiepSummaryRecord bie = bieService.getTopLevelAsbiepSummary(requesterUser, request.topLevelAsbiepId());
        ScoreUser owner = findOwner(requesterUser, bie.owner().userId(), "BIE");
        bieService.assertOwnershipTransferable(owner, bie);

        String token = transferRequests.issue(new Request("BIE", bie.topLevelAsbiepId().value(),
                requesterUser.userId(), owner.userId()));
        notifyOwner(requesterUser, owner, OwnershipTransferRequestSubject.ofBie(bie), token);
        return ResponseEntity.accepted().build();
    }

    /** Asks the current owner of a BIE Package to transfer it to the requester. */
    @PostMapping(value = "/bie-package-ownership-transfer-request")
    public ResponseEntity<Void> requestBiePackageOwnershipTransfer(
            @AuthenticationPrincipal AuthenticatedPrincipal requester,
            @RequestBody BiePackageOwnershipTransferRequestMail request) {
        ScoreUser requesterUser = sessionService.asScoreUser(requester);
        BiePackageSummaryRecord biePackage = biePackageQueryService.getBiePackageSummary(requesterUser, request.biePackageId());
        if (biePackage == null) {
            throw new IllegalArgumentException("Not found the BIE Package.");
        }
        ScoreUser owner = findOwner(requesterUser, biePackage.owner().userId(), "BIE Package");
        biePackageCommandService.assertOwnershipTransferable(owner, requesterUser, biePackage);

        String token = transferRequests.issue(new Request("BIE_PACKAGE", biePackage.biePackageId().value(),
                requesterUser.userId(), owner.userId()));
        notifyOwner(requesterUser, owner, OwnershipTransferRequestSubject.ofBiePackage(biePackage), token);
        return ResponseEntity.accepted().build();
    }

    /** Asks the current owner of a core component (an ACC, an ASCCP, a BCCP or a DT) to transfer it to the requester. */
    @PostMapping(value = "/cc-ownership-transfer-request")
    public ResponseEntity<Void> requestCcOwnershipTransfer(
            @AuthenticationPrincipal AuthenticatedPrincipal requester,
            @RequestBody CcOwnershipTransferRequestMail request) {
        ScoreUser requesterUser = sessionService.asScoreUser(requester);
        CcOwnershipSubject cc = ccQueryService.getOwnershipSubject(requesterUser, request.ccType(), request.manifestId());
        ScoreUser owner = findOwner(requesterUser, cc.owner().userId(), "core component");
        ccCommandService.assertOwnershipTransferable(owner, cc);

        String token = transferRequests.issue(new Request(cc.type(), cc.manifestId(),
                requesterUser.userId(), owner.userId()));
        notifyOwner(requesterUser, owner, OwnershipTransferRequestSubject.ofCoreComponent(cc), token);
        return ResponseEntity.accepted().build();
    }

    /**
     * The request that the link of a mail stands for, as the server stored it. Only the owner it was sent to, or an
     * administrator, can see it, and so only they are told whether it was answered or the owner has changed since. To anybody
     * else a request that waits and one that was answered are the same (not theirs), and a token that is unknown or expired is
     * a request that is not valid.
     */
    @GetMapping(value = "/ownership-transfer-requests/{token}")
    public OwnershipTransferRequestDetail getOwnershipTransferRequest(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("token") String token) {
        ScoreUser requesterUser = sessionService.asScoreUser(user);
        Optional<Request> pending = transferRequests.find(token);
        boolean answered = pending.isEmpty();
        Request request = pending.or(() -> transferRequests.findAnswered(token))
                .orElseThrow(() -> new IllegalArgumentException("The link of this request is not valid or has expired."));
        if (!requesterUser.isAdministrator() && !request.ownerId().equals(requesterUser.userId())) {
            throw new AccessControlException(requesterUser);
        }
        ScoreUser asker = sessionService.getScoreUserByUserId(request.requesterId());
        ScoreUser owner = sessionService.getScoreUserByUserId(request.ownerId());
        if (asker == null || owner == null) {
            throw new IllegalArgumentException("The link of this request is not valid or has expired.");
        }
        String status = answered ? "ANSWERED"
                : request.ownerId().equals(currentOwnerId(requesterUser, request)) ? "PENDING" : "OWNER_CHANGED";
        return new OwnershipTransferRequestDetail(status, request.subjectType(), request.subjectId(),
                asker.username(), owner.username());
    }

    /** Ends the request once it is done: it stays, marked as answered, so its link cannot be used again. */
    @DeleteMapping(value = "/ownership-transfer-requests/{token}")
    public ResponseEntity<Void> endOwnershipTransferRequest(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("token") String token) {
        ScoreUser requesterUser = sessionService.asScoreUser(user);
        transferRequests.find(token).ifPresent(request -> {
            if (!requesterUser.isAdministrator() && !request.ownerId().equals(requesterUser.userId())) {
                throw new AccessControlException(requesterUser);
            }
            transferRequests.markAnswered(token);
        });
        return ResponseEntity.noContent().build();
    }

    private UserId currentOwnerId(ScoreUser requester, Request request) {
        return switch (request.subjectType()) {
            case "BIE" -> bieService.getTopLevelAsbiepSummary(requester, new TopLevelAsbiepId(request.subjectId()))
                    .owner().userId();
            case "BIE_PACKAGE" -> {
                BiePackageSummaryRecord biePackage = biePackageQueryService.getBiePackageSummary(
                        requester, new BiePackageId(request.subjectId()));
                yield (biePackage == null) ? null : biePackage.owner().userId();
            }
            case "ACC", "ASCCP", "BCCP", "DT" ->
                    ccQueryService.getOwnershipSubject(requester, request.subjectType(), request.subjectId())
                            .owner().userId();
            default -> throw new IllegalArgumentException("The link of this request is not valid or has expired.");
        };
    }

    /** Tells the owner of the request by mail and by message: the two are independent of each other, each is a call of its own. */
    private void notifyOwner(ScoreUser requester, ScoreUser owner, OwnershipTransferRequestSubject subject, String token) {
        mailService.sendOwnershipTransferRequest(requester, owner, subject, token, transferRequests.validity());
        messageCommandService.sendOwnershipTransferRequest(requester, owner, subject, token, transferRequests.validity());
    }

    /** The owner who gets the request; the requester cannot ask for what they own already. */
    private ScoreUser findOwner(ScoreUser requester, UserId ownerId, String subject) {
        ScoreUser owner = sessionService.getScoreUserByUserId(ownerId);
        if (owner == null) {
            throw new IllegalArgumentException("Not found an owner of the " + subject + ".");
        }
        if (owner.userId().equals(requester.userId())) {
            throw new IllegalArgumentException("The " + subject + " is already owned by the requester.");
        }
        return owner;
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
