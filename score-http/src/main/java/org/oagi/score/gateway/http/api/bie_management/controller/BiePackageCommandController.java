package org.oagi.score.gateway.http.api.bie_management.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.oagi.score.gateway.http.api.bie_management.controller.payload.*;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageId;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.service.BiePackageCommandService;
import org.oagi.score.gateway.http.api.bie_management.service.BiePackageQueryService;
import org.oagi.score.gateway.http.api.mail.service.MailService;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.model.base.ScoreDataAccessException;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@Tag(name = "BIE Package - Commands", description = "API for creating, updating, and deleting BIE packages")
@RequestMapping("/bie-packages")
public class BiePackageCommandController {

    @Autowired
    private BiePackageCommandService biePackageCommandService;

    @Autowired
    private BiePackageQueryService biePackageQueryService;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private MailService mailService;

    @PostMapping()
    public CreateBiePackageResponse createBiePackage(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestBody CreateBiePackageRequest request) {

        BiePackageId newBiePackageId = biePackageCommandService.create(
                sessionService.asScoreUser(user), request);
        return new CreateBiePackageResponse(newBiePackageId, "success", "");
    }

    @PutMapping(value = "/{biePackageId:[\\d]+}")
    public void updateBiePackage(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("biePackageId") BiePackageId biePackageId,
            @RequestBody UpdateBiePackageRequest request) {

        biePackageCommandService.update(
                sessionService.asScoreUser(user), request.withBiePackageId(biePackageId));
    }

    @PostMapping(value = "/{biePackageId:[\\d]+}/copy")
    public ResponseEntity copy(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("biePackageId") BiePackageId biePackageId) {

        // A single package for now; the request keeps the bulk form for a later bulk copy.
        biePackageCommandService.copy(sessionService.asScoreUser(user),
                new CopyBiePackageRequest(List.of(biePackageId)));

        return ResponseEntity.accepted().build();
    }

    @DeleteMapping(value = "/{biePackageId:[\\d]+}")
    public void discardBiePackage(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("biePackageId") BiePackageId biePackageId) throws ScoreDataAccessException {

        discardBiePackage(user, new DiscardBiePackageRequest(Arrays.asList(biePackageId)));
    }

    @DeleteMapping()
    public void discardBiePackage(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @RequestBody DiscardBiePackageRequest request) throws ScoreDataAccessException {

        biePackageCommandService.discard(sessionService.asScoreUser(user), request);
    }

    @PatchMapping(value = "/{biePackageId:[\\d]+}/transfer")
    public ResponseEntity<Map<String, String>> transferOwnership(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("biePackageId") BiePackageId biePackageId,
            @RequestBody BiePackageTransferOwnershipRequest request) {

        ScoreUser targetUser = sessionService.getScoreUserByUsername(request.targetLoginId());
        if (targetUser == null) {
            throw new IllegalArgumentException("Not found a target user.");
        }

        boolean transferred = biePackageCommandService.transferOwnership(
                sessionService.asScoreUser(user), biePackageId, targetUser);
        // The transfer is done. A notification that cannot be sent is reported next to the success, not as a failure.
        if (transferred && (request.sendNotification() != null && request.sendNotification())) {
            ScoreUser requester = sessionService.asScoreUser(user);
            // The name and the link in the mail are the server's, not what the request carries.
            Optional<String> warning = mailService.sendNotification(requester, () -> {
                BiePackageSummaryRecord biePackage = biePackageQueryService.getBiePackageSummary(requester, biePackageId);
                return mailService.biePackageOwnershipTransferAcceptance(
                        targetUser, biePackageId, biePackage.name(), biePackage.versionName(), biePackage.versionId());
            });
            if (warning.isPresent()) {
                return ResponseEntity.ok(Map.of("notificationWarning", warning.get()));
            }
        }
        return ResponseEntity.ok().build();
    }

    @PatchMapping(value = "/{biePackageId:[\\d]+}/revise")
    public ReviseBiePackageResponse amendBiePackage(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("biePackageId") BiePackageId biePackageId) {

        return new ReviseBiePackageResponse(
                biePackageCommandService.revise(sessionService.asScoreUser(user), biePackageId),
                biePackageId);
    }

    @PostMapping(value = "/{biePackageId:[\\d]+}/bies")
    public ResponseEntity addBieToBiePackage(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("biePackageId") BiePackageId biePackageId,
            @RequestBody AddBieToBiePackageRequest request) throws ScoreDataAccessException {

        biePackageCommandService.addBieToBiePackage(
                sessionService.asScoreUser(user), biePackageId, request.topLevelAsbiepIdList()
        );

        return ResponseEntity.accepted().build();
    }

    @PatchMapping(value = "/{biePackageId:[\\d]+}/bies/{prevTopLevelAsbiepId:[\\d]+}/amend/{topLevelAsbiepId:[\\d]+}")
    public ResponseEntity replaceBieInBiePackage(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("biePackageId") BiePackageId biePackageId,
            @PathVariable("prevTopLevelAsbiepId") TopLevelAsbiepId prevTopLevelAsbiepId,
            @PathVariable("topLevelAsbiepId") TopLevelAsbiepId topLevelAsbiepId) throws ScoreDataAccessException {

        biePackageCommandService.replaceBieInBiePackage(
                sessionService.asScoreUser(user), biePackageId, prevTopLevelAsbiepId, topLevelAsbiepId
        );

        return ResponseEntity.noContent().build();
    }

    @DeleteMapping(value = "/{biePackageId:[\\d]+}/bies/{topLevelAsbiepId:\\d+}")
    public ResponseEntity deleteBieInBiePackage(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("biePackageId") BiePackageId biePackageId,
            @PathVariable("topLevelAsbiepId") TopLevelAsbiepId topLevelAsbiepId) throws ScoreDataAccessException {

        biePackageCommandService.deleteBieInBiePackage(
                sessionService.asScoreUser(user), biePackageId, Arrays.asList(topLevelAsbiepId)
        );

        return ResponseEntity.noContent().build();
    }

    @DeleteMapping(value = "/{biePackageId:[\\d]+}/bies")
    public ResponseEntity deleteBieInBiePackage(
            @AuthenticationPrincipal AuthenticatedPrincipal user,
            @PathVariable("biePackageId") BiePackageId biePackageId,
            @RequestBody DeleteBieInBiePackageRequest request) throws ScoreDataAccessException {

        biePackageCommandService.deleteBieInBiePackage(
                sessionService.asScoreUser(user), biePackageId, request.topLevelAsbiepIdList()
        );

        return ResponseEntity.noContent().build();
    }

//    @RequestMapping(value = "/{biePackageId:\\d+}/uplifting", method = RequestMethod.POST)
//    public ResponseEntity upliftBiePackage(@AuthenticationPrincipal AuthenticatedPrincipal user,
//                                           @PathVariable("biePackageId") BiePackageId biePackageId,
//                                           @RequestBody UpliftBiePackageRequest request) throws ScoreDataAccessException {
//        request.setRequester(sessionService.asScoreUser(user));
//        request.setBiePackageId(biePackageId);
//
//        biePackageCommandService.upliftBiePackage(request);
//        return ResponseEntity.noContent().build();
//    }
}
