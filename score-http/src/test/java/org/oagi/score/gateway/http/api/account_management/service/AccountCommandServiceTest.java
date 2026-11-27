package org.oagi.score.gateway.http.api.account_management.service;

import org.oagi.score.gateway.http.api.account_management.controller.payload.AccountCreateRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;
import org.oagi.score.gateway.http.api.DataAccessForbiddenException;
import org.oagi.score.gateway.http.api.account_management.controller.payload.UpdateAccountRequest;
import org.oagi.score.gateway.http.api.account_management.controller.payload.UpdateEmailRequest;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.api.mail.service.MailService;
import org.oagi.score.gateway.http.api.account_management.model.AccountDetailsRecord;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.repository.AccountCommandRepository;
import org.oagi.score.gateway.http.api.account_management.repository.AccountQueryRepository;
import org.oagi.score.gateway.http.api.message_management.repository.MessageCommandRepository;
import org.oagi.score.gateway.http.api.passkey_management.repository.PasskeyCommandRepository;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountCommandServiceTest {

    @Test
    void createRefusesABlankLoginId() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ScoreUser requester = mock(ScoreUser.class);
        when(requester.isAdministrator()).thenReturn(true);

        assertThatThrownBy(() -> service.create(requester, new AccountCreateRequest(
                "   ", "password", "User", "Org", false, false, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        org.mockito.Mockito.verifyNoInteractions(repositoryFactory);
    }

    @Test
    void updateByNonAdminDoesNotWriteAdminFlag() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        AccountCommandRepository command = mock(AccountCommandRepository.class);
        UserId userId = new UserId(BigInteger.ONE);
        ScoreUser requester = new ScoreUser(userId, "user", "User", null, false, List.of(ScoreRole.END_USER));
        UpdateAccountRequest request = new UpdateAccountRequest(
                userId, "user", true, "User", "Org", null);

        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "passwordEncoder", passwordEncoder);
        when(repositoryFactory.accountCommandRepository(requester, passwordEncoder)).thenReturn(command);

        service.update(requester, request);

        ArgumentCaptor<Boolean> adminCaptor = ArgumentCaptor.forClass(Boolean.class);
        verify(command).update(eq(userId), eq("user"), eq("User"), eq("Org"), adminCaptor.capture(), eq(null));
        assertThat(adminCaptor.getValue()).isNull();
    }

    @Test
    void updateRefusesABlankLoginId() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        UserId userId = new UserId(BigInteger.ONE);
        ScoreUser requester = new ScoreUser(userId, "user", "User", null, false, List.of(ScoreRole.END_USER));

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> service.update(requester,
                new UpdateAccountRequest(userId, "  ", true, "User", "Org", null)));
        org.mockito.Mockito.verifyNoInteractions(repositoryFactory);
    }

    @Test
    void updateByAdminCanWriteAdminFlag() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        AccountCommandRepository command = mock(AccountCommandRepository.class);
        UserId userId = new UserId(BigInteger.ONE);
        ScoreUser requester = new ScoreUser(
                userId, "admin", "Admin", null, false, List.of(ScoreRole.END_USER, ScoreRole.ADMINISTRATOR));
        UpdateAccountRequest request = new UpdateAccountRequest(
                userId, "user", true, "User", "Org", null);

        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "passwordEncoder", passwordEncoder);
        when(repositoryFactory.accountCommandRepository(requester, passwordEncoder)).thenReturn(command);

        service.update(requester, request);

        ArgumentCaptor<Boolean> adminCaptor = ArgumentCaptor.forClass(Boolean.class);
        verify(command).update(eq(userId), eq("user"), eq("User"), eq("Org"), adminCaptor.capture(), eq(null));
        assertThat(adminCaptor.getValue()).isTrue();
    }

    @Test
    void updateRejectsNewPasswordOnOwnAccount() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        UserId userId = new UserId(BigInteger.ONE);
        ScoreUser requester = new ScoreUser(
                userId, "admin", "Admin", null, false, List.of(ScoreRole.END_USER, ScoreRole.ADMINISTRATOR));
        UpdateAccountRequest request = new UpdateAccountRequest(
                userId, "admin", true, "Admin", "Org", "newpass");

        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);

        assertThatThrownBy(() -> service.update(requester, request))
                .isInstanceOf(DataAccessForbiddenException.class);
        verify(repositoryFactory, never()).accountCommandRepository(eq(requester), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void updateByAdminCanResetNewPasswordOfAnotherAccount() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        AccountCommandRepository command = mock(AccountCommandRepository.class);
        UserId adminId = new UserId(BigInteger.ONE);
        UserId targetId = new UserId(BigInteger.TWO);
        ScoreUser requester = new ScoreUser(
                adminId, "admin", "Admin", null, false, List.of(ScoreRole.END_USER, ScoreRole.ADMINISTRATOR));
        UpdateAccountRequest request = new UpdateAccountRequest(
                targetId, "user", false, "User", "Org", "newpass");

        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "passwordEncoder", passwordEncoder);
        when(repositoryFactory.accountCommandRepository(requester, passwordEncoder)).thenReturn(command);

        service.update(requester, request);

        verify(command).update(eq(targetId), eq("user"), eq("User"), eq("Org"), eq(false), eq("newpass"));
    }

    @Test
    void discardRemovesThePasskeyDataBeforeTheAccount() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        AccountCommandRepository command = mock(AccountCommandRepository.class);
        PasskeyCommandRepository passkeyCommand = mock(PasskeyCommandRepository.class);
        MessageCommandRepository messageCommand = mock(MessageCommandRepository.class);
        UserId target = new UserId(BigInteger.TEN);
        ScoreUser admin = new ScoreUser(new UserId(BigInteger.ONE), "admin", "Admin", null, true,
                List.of(ScoreRole.ADMINISTRATOR));

        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "passwordEncoder", passwordEncoder);
        when(repositoryFactory.accountCommandRepository(admin, passwordEncoder)).thenReturn(command);
        when(repositoryFactory.passkeyCommandRepository(admin)).thenReturn(passkeyCommand);
        when(repositoryFactory.messageCommandRepository(admin)).thenReturn(messageCommand);
        when(repositoryFactory.accountQueryRepository(admin)).thenReturn(mock(AccountQueryRepository.class));
        when(command.delete(target)).thenReturn(true);

        assertThat(service.discard(admin, target)).isTrue();

        // app_webauthn_user refers to app_user, so deleting the account first would fail on the foreign key
        InOrder inOrder = inOrder(passkeyCommand, messageCommand, command);
        inOrder.verify(passkeyCommand).deletePasskeyDataByUserId(target);
        inOrder.verify(messageCommand).deleteMessagesReceivedBy(target);
        inOrder.verify(command).delete(target);
    }

    @Test
    void discardRefusesAnAccountThatDataRefersToBeforeItRemovesAnything() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        AccountQueryRepository query = mock(AccountQueryRepository.class);
        UserId target = new UserId(BigInteger.TEN);
        ScoreUser admin = new ScoreUser(new UserId(BigInteger.ONE), "admin", "Admin", null, true,
                List.of(ScoreRole.ADMINISTRATOR));
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        when(repositoryFactory.accountQueryRepository(admin)).thenReturn(query);
        when(query.hasData(target)).thenReturn(true);

        assertThatThrownBy(() -> service.discard(admin, target))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot be removed");
        verify(repositoryFactory).accountQueryRepository(admin);
        org.mockito.Mockito.verifyNoMoreInteractions(repositoryFactory);
    }

    @Test
    void setEnableByNonAdminDeveloperOnAdminTargetThrowsAccessControlException() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        AccountQueryRepository query = mock(AccountQueryRepository.class);
        AccountCommandRepository command = mock(AccountCommandRepository.class);
        UserId target = new UserId(BigInteger.TEN);
        ScoreUser developer = new ScoreUser(new UserId(BigInteger.ONE), "developer", "Developer", null, false,
                List.of(ScoreRole.DEVELOPER));
        AccountDetailsRecord targetAccountDetails = accountDetails(target, true, true);

        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "passwordEncoder", passwordEncoder);
        when(repositoryFactory.accountQueryRepository(developer)).thenReturn(query);
        when(query.getAccountDetails(target)).thenReturn(targetAccountDetails);

        assertThatThrownBy(() -> service.setEnable(developer, target, false))
                .isInstanceOf(AccessControlException.class);

        verify(repositoryFactory, never()).accountCommandRepository(developer, passwordEncoder);
    }

    @Test
    void setEnableByAdministratorOnAdminTargetSucceeds() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        AccountQueryRepository query = mock(AccountQueryRepository.class);
        AccountCommandRepository command = mock(AccountCommandRepository.class);
        UserId target = new UserId(BigInteger.TEN);
        ScoreUser admin = new ScoreUser(new UserId(BigInteger.ONE), "admin", "Admin", null, false,
                List.of(ScoreRole.DEVELOPER, ScoreRole.ADMINISTRATOR));
        AccountDetailsRecord targetAccountDetails = accountDetails(target, true, true);
        SessionService sessionService = mock(SessionService.class);

        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "passwordEncoder", passwordEncoder);
        ReflectionTestUtils.setField(service, "sessionService", sessionService);
        when(repositoryFactory.accountQueryRepository(admin)).thenReturn(query);
        when(query.getAccountDetails(target)).thenReturn(targetAccountDetails);
        when(repositoryFactory.accountCommandRepository(admin, passwordEncoder)).thenReturn(command);

        service.setEnable(admin, target, false);

        verify(command).setEnabled(target, false);
    }

    @Test
    void setEnableByNonAdminDeveloperOnNonAdminTargetSucceeds() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        AccountQueryRepository query = mock(AccountQueryRepository.class);
        AccountCommandRepository command = mock(AccountCommandRepository.class);
        UserId target = new UserId(BigInteger.TEN);
        ScoreUser developer = new ScoreUser(new UserId(BigInteger.ONE), "developer", "Developer", null, false,
                List.of(ScoreRole.DEVELOPER));
        AccountDetailsRecord targetAccountDetails = accountDetails(target, true, false);
        SessionService sessionService = mock(SessionService.class);

        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "passwordEncoder", passwordEncoder);
        ReflectionTestUtils.setField(service, "sessionService", sessionService);
        when(repositoryFactory.accountQueryRepository(developer)).thenReturn(query);
        when(query.getAccountDetails(target)).thenReturn(targetAccountDetails);
        when(repositoryFactory.accountCommandRepository(developer, passwordEncoder)).thenReturn(command);

        service.setEnable(developer, target, false);

        verify(command).setEnabled(target, false);
    }

    @Test
    void theEmailValidationMailHoldsTheTokenTheServerIssuedAndNoLinkOfTheRequest() {
        AccountCommandService service = new AccountCommandService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        AccountQueryRepository query = mock(AccountQueryRepository.class);
        ApplicationConfigurationQueryService configService = mock(ApplicationConfigurationQueryService.class);
        EmailValidationTokenStore tokens = mock(EmailValidationTokenStore.class);
        MailService mailService = mock(MailService.class);
        UserId userId = new UserId(BigInteger.ONE);
        ScoreUser requester = new ScoreUser(userId, "user", "User", "email@example.com", false, List.of(ScoreRole.END_USER));

        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "configService", configService);
        ReflectionTestUtils.setField(service, "emailValidationTokens", tokens);
        ReflectionTestUtils.setField(service, "mailService", mailService);
        when(configService.isFunctionsRequiringEmailTransmissionEnabled(requester)).thenReturn(true);
        when(repositoryFactory.accountQueryRepository(requester)).thenReturn(query);
        when(query.getAccountDetails(userId)).thenReturn(accountDetails(userId, true, false));
        when(tokens.issue(eq(userId), eq("new@example.com"), any())).thenReturn("token");

        service.sendEmailValidationRequest(requester, new UpdateEmailRequest("new@example.com"));

        verify(mailService).sendEmailValidation(requester, "token");
    }

    private static AccountDetailsRecord accountDetails(UserId userId, boolean enabled, boolean admin) {
        return new AccountDetailsRecord(userId, "login", "name", "org", "email@example.com",
                false, admin, enabled, true, false,
                null, null, null, null, null, null, null, null);
    }

}
