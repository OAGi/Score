package org.oagi.score.gateway.http.api.account_management.service;

import org.oagi.score.gateway.http.api.DataAccessForbiddenException;
import org.oagi.score.gateway.http.api.account_management.controller.payload.AccountCreateRequest;
import org.oagi.score.gateway.http.api.account_management.controller.payload.UpdateAccountRequest;
import org.oagi.score.gateway.http.api.account_management.controller.payload.UpdateEmailRequest;
import org.oagi.score.gateway.http.api.account_management.controller.payload.UpdatePasswordRequest;
import org.oagi.score.gateway.http.api.account_management.model.AccountDetailsRecord;
import org.oagi.score.gateway.http.api.account_management.model.OAuth2UserRecord;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.api.mail.service.MailService;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.SpringSecurityMessageSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.time.Duration;
import java.util.Objects;

import static org.springframework.util.StringUtils.hasLength;

@Service
@Transactional
public class AccountCommandService {

    private static final Duration EMAIL_VALIDATION_VALIDITY = Duration.ofMinutes(10);

    private final MessageSourceAccessor messages = SpringSecurityMessageSource.getAccessor();

    @Autowired
    private RepositoryFactory repositoryFactory;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private ApplicationConfigurationQueryService configService;

    @Autowired
    private MailService mailService;

    @Autowired
    private EmailValidationTokenStore emailValidationTokens;

    public UserId create(ScoreUser requester, AccountCreateRequest request) {
        if (!requester.isAdministrator()) {
            throw new DataAccessForbiddenException("Only admin user can create a new account.");
        }
        if (!StringUtils.hasText(request.loginId())) {
            throw new IllegalArgumentException("Login ID must not be blank.");
        }

        var command = repositoryFactory.accountCommandRepository(requester, passwordEncoder);
        UserId appUserId = command.create(request.loginId(),
                (request.oAuth2UserId() == null) ? request.password() : null,
                request.name(),
                request.organization(),
                request.developer(),
                request.admin());

        if (request.oAuth2UserId() != null && hasLength(request.sub())) {
            var query = repositoryFactory.accountQueryRepository(requester);
            OAuth2UserRecord oAuth2UserRecord = query.getOAuth2User(request.oAuth2UserId(), request.sub());
            if (oAuth2UserRecord == null) {
                throw new IllegalStateException("Cannot find OAuth2 account");
            }
            command.linkOAuth2User(request.oAuth2UserId(), appUserId);
        }

        return appUserId;
    }

    public boolean update(ScoreUser requester, UpdateAccountRequest request) {

        if (!requester.isAdministrator()) {
            if (!requester.userId().equals(request.userId())) {
                throw new DataAccessForbiddenException("Only allowed to update the account by the owner.");
            }
        }

        // A password of one's own account must be changed through updatePassword, which verifies the old password.
        if (requester.userId().equals(request.userId()) && hasLength(request.newPassword())) {
            throw new DataAccessForbiddenException("The password of your own account can only be changed with the current password.");
        }

        if (request.loginId() != null && !StringUtils.hasText(request.loginId())) {
            throw new IllegalArgumentException("Login ID must not be blank.");
        }

        var command = repositoryFactory.accountCommandRepository(requester, passwordEncoder);
        Boolean admin = requester.isAdministrator() ? request.admin() : null;
        boolean updated = command.update(request.userId(),
                request.loginId(),
                request.username(),
                request.organization(),
                admin,
                hasLength(request.newPassword()) ? validate(request.newPassword()) : null);

        return updated;
    }

    public boolean updatePassword(ScoreUser requester, UpdatePasswordRequest request) {

        var query = repositoryFactory.accountQueryRepository(requester);
        if (!matches(request.oldPassword(), query.getEncodedPassword(requester.userId()))) {
            throw new IllegalArgumentException("Invalid old password");
        }

        String newPassword = validate(request.newPassword());
        var command = repositoryFactory.accountCommandRepository(requester, passwordEncoder);
        return command.updatePassword(newPassword);
    }

    private String validate(String password) {
        if (!StringUtils.hasLength(password) || password.length() < 5) {
            throw new IllegalArgumentException("Password must be at least 5 characters.");
        }
        return password;
    }

    private boolean matches(String rawPassword, String encodedPassword) {
        return passwordEncoder.matches(rawPassword, encodedPassword);
    }

    public boolean updateEmail(ScoreUser requester, UpdateEmailRequest request) {

        var query = repositoryFactory.accountQueryRepository(requester);
        AccountDetailsRecord accountDetails = query.getAccountDetails(requester.userId());
        if (Objects.equals(request.email(), accountDetails.email())) {
            return false;
        }

        var command = repositoryFactory.accountCommandRepository(requester, passwordEncoder);
        boolean updated = command.updateEmail(request.email());
        if (updated) {

            // reload
            requester = sessionService.getScoreUserByUserId(requester.userId());

            sendEmailValidationAsBestEffort(requester, request);
        }

        return updated;
    }

    /**
     * Sends the link that verifies the new address, without failing the change of the address when it cannot be sent (the user can
     * ask for the link again). The failure must not cross the {@link MailService}: a failure that leaves a transactional bean marks
     * the transaction of the change as rollback-only, even when it is caught here, and the commit then fails and undoes the change.
     */
    private void sendEmailValidationAsBestEffort(ScoreUser requester, UpdateEmailRequest request) {
        if (!configService.isFunctionsRequiringEmailTransmissionEnabled(requester)) {
            return;
        }
        String q = emailValidationTokens.issue(requester.userId(), request.email(), EMAIL_VALIDATION_VALIDITY);
        mailService.sendNotification(requester,
                () -> mailService.emailValidation(requester, q, EMAIL_VALIDATION_VALIDITY));
    }

    public void sendEmailValidationRequest(ScoreUser requester, UpdateEmailRequest request) {
        if (!configService.isFunctionsRequiringEmailTransmissionEnabled(requester)) {
            throw new IllegalStateException("The 'Email-Based Workflows' feature is disabled. Please enable it in the 'Application Settings'.");
        }

        var query = repositoryFactory.accountQueryRepository(requester);
        AccountDetailsRecord accountDetails = query.getAccountDetails(requester.userId());

        // A random token that only the server knows, for any account: it has no password to key a link with, or has one that the user
        // could know of (the login ID is not a secret either).
        String q = emailValidationTokens.issue(accountDetails.userId(), request.email(), EMAIL_VALIDATION_VALIDITY);

        // The link in the mail is built from the application's own address, not taken from the request.
        mailService.sendEmailValidation(requester, q, EMAIL_VALIDATION_VALIDITY);
    }

    public void verifyEmailValidation(ScoreUser requester, String q) {

        var query = repositoryFactory.accountQueryRepository(requester);
        AccountDetailsRecord accountDetails = query.getAccountDetails(requester.userId());

        if (accountDetails.emailVerified()) {
            throw new IllegalArgumentException("The email address has already been verified.");
        }

        if (!emailValidationTokens.consume(accountDetails.userId(), accountDetails.email(), q)) {
            throw new IllegalArgumentException("The request does not seem to be intended for the current user, contains "
                    + "incorrect information, has been used, or has expired.");
        }

        var command = repositoryFactory.accountCommandRepository(requester, passwordEncoder);
        command.setEmailVerified(accountDetails.userId(), true);
    }

    public void delinkOAuth2User(ScoreUser requester, UserId userId) {

        if (!requester.isAdministrator()) {
            throw new AccessControlException(requester);
        }

        var command = repositoryFactory.accountCommandRepository(requester, passwordEncoder);
        command.delinkOAuth2User(userId);
    }

    public boolean discard(ScoreUser requester, UserId userId) {

        if (!requester.isAdministrator()) {
            throw new AccessControlException(requester);
        }
        // Checked before anything is removed: some references have no foreign key, and would be left dangling.
        if (repositoryFactory.accountQueryRepository(requester).hasData(userId)) {
            throw new IllegalArgumentException("The account cannot be removed, because there is data that it created, " +
                    "updated or owns, or a message that it sent. Disable the account instead.");
        }

        // app_webauthn_user refers to app_user, and registering starts creating it before any passkey exists.
        repositoryFactory.passkeyCommandRepository(requester).deletePasskeyDataByUserId(userId);
        // a message refers to its recipient, and a passkey change sends the user one
        repositoryFactory.messageCommandRepository(requester).deleteMessagesReceivedBy(userId);
        var command = repositoryFactory.accountCommandRepository(requester, passwordEncoder);
        return command.delete(userId);
    }

    public void setEnable(ScoreUser requester, UserId targetUserId, boolean enabled) {
        if (!requester.isDeveloper()) {
            throw new InsufficientAuthenticationException(
                    messages.getMessage(
                            "ExceptionTranslationFilter.insufficientAuthentication",
                            "Full authentication is required to access this resource"));
        }

        var query = repositoryFactory.accountQueryRepository(requester);
        AccountDetailsRecord targetAccountDetails = query.getAccountDetails(targetUserId);
        if (targetAccountDetails == null) {
            throw new IllegalArgumentException();
        }

        if (targetAccountDetails.admin() && !requester.isAdministrator()) {
            throw new AccessControlException(requester);
        }

        boolean prevEnabled = targetAccountDetails.enabled();
        if (prevEnabled != enabled) {
            var command = repositoryFactory.accountCommandRepository(requester, passwordEncoder);
            command.setEnabled(targetAccountDetails.userId(), enabled);
        }

        if (!enabled) {
            sessionService.invalidateByUsername(targetAccountDetails.loginId());
        }
    }

    @Transactional
    public void transferOwnership(ScoreUser requester, UserId targetUserId) {
        if (!requester.isAdministrator()) {
            throw new InsufficientAuthenticationException(
                    messages.getMessage(
                            "ExceptionTranslationFilter.insufficientAuthentication",
                            "Full authentication is required to access this resource"));
        }

        var query = repositoryFactory.accountQueryRepository(requester);
        AccountDetailsRecord targetAccountDetails = query.getAccountDetails(targetUserId);
        if (targetAccountDetails == null) {
            throw new IllegalArgumentException();
        }

        var command = repositoryFactory.accountCommandRepository(requester, passwordEncoder);
        command.updateOwnerUser(targetAccountDetails.userId());
    }

}
