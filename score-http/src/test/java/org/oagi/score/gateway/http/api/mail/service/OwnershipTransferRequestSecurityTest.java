package org.oagi.score.gateway.http.api.mail.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.service.BiePackageQueryService;
import org.oagi.score.gateway.http.api.bie_management.service.BieService;
import org.oagi.score.gateway.http.api.cc_management.service.CcQueryService;
import org.oagi.score.gateway.http.api.mail.controller.MailController;
import org.oagi.score.gateway.http.api.mail.controller.payload.BieOwnershipTransferRequestMail;
import org.oagi.score.gateway.http.api.mail.controller.payload.OwnershipTransferRequestDetail;
import org.oagi.score.gateway.http.api.mail.service.OwnershipTransferRequestStore.Request;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * What a link of an ownership transfer request does when somebody changes it, writes it, uses it as another user or uses it
 * again. The real token store and the real controller work together; the services around them are mocks. A transfer itself
 * is made by the endpoints that were there before, which check who owns what, so what is tried here is what the link can show.
 */
class OwnershipTransferRequestSecurityTest {

    private static final UserId ASKER_ID = new UserId(BigInteger.ONE);
    private static final UserId OWNER_ID = new UserId(BigInteger.TWO);
    private static final UserId OTHER_ID = new UserId(BigInteger.TEN);
    private static final UserId ADMIN_ID = new UserId(BigInteger.valueOf(11));
    private static final TopLevelAsbiepId BIE_ID = new TopLevelAsbiepId(BigInteger.valueOf(123));
    private static final String NOT_VALID = "The link of this request is not valid or has expired.";

    private final Map<String, String> redis = new HashMap<>();
    private final MailService mailService = mock(MailService.class);
    private final BieService bieService = mock(BieService.class);
    private final BiePackageQueryService biePackageQueryService = mock(BiePackageQueryService.class);
    private final CcQueryService ccQueryService = mock(CcQueryService.class);
    private final SessionService sessionService = mock(SessionService.class);
    private final org.oagi.score.gateway.http.api.bie_management.service.BiePackageCommandService biePackageCommandService =
            mock(org.oagi.score.gateway.http.api.bie_management.service.BiePackageCommandService.class);
    private final org.oagi.score.gateway.http.api.cc_management.service.CcCommandService ccCommandService =
            mock(org.oagi.score.gateway.http.api.cc_management.service.CcCommandService.class);
    private final AuthenticatedPrincipal principal = mock(AuthenticatedPrincipal.class);
    private final MailController controller = new MailController();
    private OwnershipTransferRequestStore store;

    private final ScoreUser asker = user(ASKER_ID, "asker", ScoreRole.END_USER);
    private final ScoreUser owner = user(OWNER_ID, "owner", ScoreRole.END_USER);
    private final ScoreUser other = user(OTHER_ID, "other", ScoreRole.END_USER);
    private final ScoreUser admin = user(ADMIN_ID, "admin", ScoreRole.ADMINISTRATOR);
    /** Whoever is signed in. */
    private ScoreUser current = asker;
    private UserId ownerOfTheBie = OWNER_ID;

    private static ScoreUser user(UserId userId, String username, ScoreRole role) {
        return new ScoreUser(userId, username, username, username + "@example.com", true, List.of(role));
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(values);
        doAnswer(call -> redis.put(call.getArgument(0), call.getArgument(1)))
                .when(values).set(anyString(), anyString(), any(Duration.class));
        when(values.get(anyString())).thenAnswer(call -> redis.get(call.<String>getArgument(0)));
        when(template.delete(anyString())).thenAnswer(call -> redis.remove(call.<String>getArgument(0)) != null);
        store = new OwnershipTransferRequestStore(template, Duration.ofDays(3));

        ReflectionTestUtils.setField(controller, "mailService", mailService);
        ReflectionTestUtils.setField(controller, "bieService", bieService);
        ReflectionTestUtils.setField(controller, "biePackageQueryService", biePackageQueryService);
        ReflectionTestUtils.setField(controller, "ccQueryService", ccQueryService);
        ReflectionTestUtils.setField(controller, "sessionService", sessionService);
        ReflectionTestUtils.setField(controller, "biePackageCommandService", biePackageCommandService);
        ReflectionTestUtils.setField(controller, "ccCommandService", ccCommandService);
        ReflectionTestUtils.setField(controller, "transferRequests", store);

        when(sessionService.asScoreUser(principal)).thenAnswer(call -> current);
        when(sessionService.getScoreUserByUserId(ASKER_ID)).thenReturn(asker);
        when(sessionService.getScoreUserByUserId(OWNER_ID)).thenReturn(owner);
        when(bieService.getTopLevelAsbiepSummary(any(), any())).thenAnswer(call -> bie());
    }

    private TopLevelAsbiepSummaryRecord bie() {
        TopLevelAsbiepSummaryRecord bie = mock(TopLevelAsbiepSummaryRecord.class);
        when(bie.topLevelAsbiepId()).thenReturn(BIE_ID);
        when(bie.state()).thenReturn(org.oagi.score.gateway.http.api.bie_management.model.BieState.WIP);
        when(bie.owner()).thenReturn(new UserSummaryRecord(ownerOfTheBie, "x", "X", List.of(ScoreRole.END_USER)));
        return bie;
    }

    /** The asker asks for the BIE, and the token goes into the mail the way the server sends it. */
    private String askForTheBie() {
        ScoreUser signedIn = current;
        current = asker;
        controller.requestBieOwnershipTransfer(principal, new BieOwnershipTransferRequestMail(BIE_ID));
        current = signedIn;
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailService, atLeastOnce()).sendBieOwnershipTransferRequest(any(), any(), any(), token.capture(), any());
        return token.getValue();
    }

    private OwnershipTransferRequestDetail open(ScoreUser user, String token) {
        current = user;
        return controller.getOwnershipTransferRequest(principal, token);
    }

    // ---- the request is the server's, not the caller's

    @Test
    void theRequesterOfTheLinkIsTheUserWhoWasSignedInWhenAsking() {
        String token = askForTheBie();

        assertThat(open(owner, token)).isEqualTo(
                new OwnershipTransferRequestDetail("PENDING", "BIE", BIE_ID.value(), "asker", "owner"));
    }

    @Test
    void theTokenIsRandomUrlSafeAndKeptOnlyAsAHash() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            tokens.add(store.issue(new Request("BIE", BIE_ID.value(), ASKER_ID, OWNER_ID)));
        }

        assertThat(tokens).hasSize(500);
        assertThat(tokens).allMatch(token -> token.matches("[A-Za-z0-9_-]{43}"));
        assertThat(redis.keySet()).noneMatch(key -> tokens.stream().anyMatch(key::contains));
        assertThat(redis.values()).noneMatch(value -> tokens.stream().anyMatch(value::contains));
    }

    @Test
    void nothingIsIssuedWhenTheRequestIsRefused() {
        current = owner;

        assertThatThrownBy(() -> controller.requestBieOwnershipTransfer(
                principal, new BieOwnershipTransferRequestMail(BIE_ID))).isInstanceOf(IllegalArgumentException.class);

        assertThat(redis).isEmpty();
        verify(mailService, never()).sendBieOwnershipTransferRequest(any(), any(), any(), any(), any());
    }

    // ---- a token that was written, guessed or changed

    @Test
    void aTokenThatWasWrittenByHandIsNoRequest() {
        askForTheBie();
        List<String> forged = List.of("", " ", "x", "123", "null", "undefined", "alice", "asker", "BIE:123:1:2",
                "../../etc/passwd", "a:b:c", "*", "?", "token\nSET injected 1", "%00", "' OR '1'='1", "<script>alert(1)</script>",
                "토큰", "a".repeat(43), "A".repeat(10_000));

        for (String token : forged) {
            assertThatThrownBy(() -> open(owner, token))
                    .as("token: %s", token.length() > 40 ? token.substring(0, 40) + "…" : token)
                    .isInstanceOf(IllegalArgumentException.class).hasMessage(NOT_VALID);
        }
    }

    @Test
    void aMissingTokenIsNoRequest() {
        askForTheBie();

        assertThatThrownBy(() -> open(owner, null)).isInstanceOf(IllegalArgumentException.class).hasMessage(NOT_VALID);
    }

    @Test
    void aTokenWithAnyOneCharacterChangedIsNoRequestAndTheRealOneStillWorks() {
        String token = askForTheBie();
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-";

        for (int i = 0; i < token.length(); i++) {
            char replacement = alphabet.charAt((alphabet.indexOf(token.charAt(i)) + 1) % alphabet.length());
            String changed = token.substring(0, i) + replacement + token.substring(i + 1);
            assertThatThrownBy(() -> open(owner, changed))
                    .as("character %d changed", i).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(open(owner, token).subjectId()).isEqualTo(BIE_ID.value());
    }

    @Test
    void aTokenCutShortAddedToOrChangedInCaseIsNoRequest() {
        String token = askForTheBie();

        for (String changed : List.of(token.substring(1), token.substring(0, token.length() - 1), token + "A", token + "=",
                " " + token, token + " ", token.toLowerCase(), token.toUpperCase(), token + token,
                new StringBuilder(token).reverse().toString())) {
            if (changed.equals(token)) {
                continue;
            }
            assertThatThrownBy(() -> open(owner, changed)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void eachTokenGivesBackItsOwnRequestAndNoOther() {
        String first = store.issue(new Request("BIE", BigInteger.valueOf(111), ASKER_ID, OWNER_ID));
        String second = store.issue(new Request("BIE", BigInteger.valueOf(222), ASKER_ID, OWNER_ID));

        assertThat(first).isNotEqualTo(second);
        assertThat(open(owner, first).subjectId()).isEqualTo(BigInteger.valueOf(111));
        assertThat(open(owner, second).subjectId()).isEqualTo(BigInteger.valueOf(222));
    }

    // ---- a token that is used by the wrong user

    @Test
    void aUserWhoIsNotTheOwnerCannotSeeTheRequestWithTheRightToken() {
        String token = askForTheBie();

        assertThatThrownBy(() -> open(other, token)).isInstanceOf(AccessControlException.class);
    }

    @Test
    void theRequesterCannotUseTheirOwnTokenInPlaceOfTheOwner() {
        String token = askForTheBie();

        assertThatThrownBy(() -> open(asker, token)).isInstanceOf(AccessControlException.class);
        assertThatThrownBy(() -> {
            current = asker;
            controller.endOwnershipTransferRequest(principal, token);
        }).isInstanceOf(AccessControlException.class);
        assertThat(open(owner, token)).isNotNull();
    }

    @Test
    void aUserWhoIsNotTheOwnerCannotEndTheRequestAndItStaysForTheOwner() {
        String token = askForTheBie();

        assertThatThrownBy(() -> {
            current = other;
            controller.endOwnershipTransferRequest(principal, token);
        }).isInstanceOf(AccessControlException.class);

        assertThat(store.find(token)).isPresent();
        assertThat(open(owner, token)).isNotNull();
    }

    @Test
    void anAdministratorCanSeeTheRequestOfAnyOwner() {
        String token = askForTheBie();

        assertThat(open(admin, token).ownerLoginId()).isEqualTo("owner");
    }

    // ---- a token that is used again, or too late

    @Test
    void aRequestThatWasEndedIsToldAsAnsweredToTheOwnerAndToAnAdministratorOnly() {
        String token = askForTheBie();
        current = owner;

        controller.endOwnershipTransferRequest(principal, token);

        assertThat(open(owner, token).status()).isEqualTo("ANSWERED");
        assertThat(open(admin, token).status()).isEqualTo("ANSWERED");
        assertThatThrownBy(() -> open(other, token)).isInstanceOf(AccessControlException.class);
        assertThatThrownBy(() -> open(asker, token)).isInstanceOf(AccessControlException.class);
        assertThat(store.find(token)).as("it cannot be answered a second time").isEmpty();
    }

    @Test
    void aStrangerCannotTellARequestThatWasAnsweredFromOneThatWaits() {
        String waiting = askForTheBie();
        String answered = askForTheBie();
        current = owner;
        controller.endOwnershipTransferRequest(principal, answered);

        for (String token : List.of(waiting, answered)) {
            assertThatThrownBy(() -> open(other, token))
                    .isInstanceOf(AccessControlException.class)
                    .hasMessage(catchThrowable(() -> open(other, waiting)).getMessage());
        }
    }

    @Test
    void aRequestThatWasAnsweredIsNotFoundByAChangedTokenAndIsNotAnsweredAgainByTheOwner() {
        String token = askForTheBie();
        current = owner;
        controller.endOwnershipTransferRequest(principal, token);
        controller.endOwnershipTransferRequest(principal, token);

        for (String changed : List.of(token + "x", token.substring(1), token.toLowerCase())) {
            assertThatThrownBy(() -> open(owner, changed)).isInstanceOf(IllegalArgumentException.class).hasMessage(NOT_VALID);
        }
        assertThat(open(owner, token).status()).isEqualTo("ANSWERED");
    }

    @Test
    void theOwnerIsToldWhenTheBieHasAnotherOwnerNowAndNobodyElseIs() {
        String token = askForTheBie();
        ownerOfTheBie = OTHER_ID;

        assertThat(open(owner, token).status()).isEqualTo("OWNER_CHANGED");
        assertThat(open(admin, token).status()).isEqualTo("OWNER_CHANGED");
        assertThatThrownBy(() -> open(other, token)).isInstanceOf(AccessControlException.class);
    }

    @Test
    void aRequestIsNoLongerValidWhenTheRequesterIsGone() {
        String token = askForTheBie();
        when(sessionService.getScoreUserByUserId(ASKER_ID)).thenReturn(null);

        assertThatThrownBy(() -> open(owner, token)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aRequestThatHasExpiredIsNoRequest() {
        String token = askForTheBie();
        redis.clear(); // what Redis does when the time of the link is over, or when it is flushed

        assertThatThrownBy(() -> open(owner, token)).isInstanceOf(IllegalArgumentException.class).hasMessage(NOT_VALID);
    }

    // ---- what the server stored is not trusted blindly either

    @Test
    void aStoredValueOfAnUnknownSubjectOrOfNoShapeIsRefusedWithoutLookingAnythingUp() {
        String unknown = store.issue(new Request("FOO", BigInteger.ONE, ASKER_ID, OWNER_ID));
        String broken = askForTheBie();
        redis.replaceAll((key, value) -> value.equals("BIE:123:1:2") ? "BIE:abc:1:2" : value);
        String brokenAnswer = store.issue(new Request("BIE", BIE_ID.value(), ASKER_ID, OWNER_ID));
        redis.replaceAll((key, value) -> value.equals("BIE:123:1:2") ? "ANSWERED:garbage" : value);

        assertThatThrownBy(() -> open(owner, unknown)).isInstanceOf(IllegalArgumentException.class).hasMessage(NOT_VALID);
        assertThatThrownBy(() -> open(owner, broken)).isInstanceOf(IllegalArgumentException.class).hasMessage(NOT_VALID);
        assertThatThrownBy(() -> open(owner, brokenAnswer)).isInstanceOf(IllegalArgumentException.class).hasMessage(NOT_VALID);
        verifyNoInteractions(ccQueryService, biePackageQueryService);
    }

    // ---- ending a request is no way to find out anything

    @Test
    void endingAnUnknownOrChangedTokenSaysNothingAndEndsNothing() {
        String token = askForTheBie();
        current = owner;

        for (String forged : List.of("", "x", token + "x", "../x", "*")) {
            assertThatCode(() -> controller.endOwnershipTransferRequest(principal, forged)).doesNotThrowAnyException();
        }

        assertThat(store.find(token)).isPresent();
    }
}
