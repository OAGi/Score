package org.oagi.score.gateway.http.api.application_management.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.application_management.model.ApplicationSettingsInfo;
import org.oagi.score.gateway.http.api.application_management.model.SMTPSettingsInfo;
import org.oagi.score.gateway.http.api.application_management.repository.ConfigurationCommandRepository;
import org.oagi.score.gateway.http.api.application_management.repository.ConfigurationQueryRepository;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.security.secret.ApplicationSecretCrypto;
import org.oagi.score.gateway.http.security.secret.ApplicationSecretUnavailableException;
import org.oagi.score.gateway.http.security.secret.ConfigurationSecretCodec;
import org.oagi.score.gateway.http.security.secret.SecretEncryptionProperties;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Issue #304: the SMTP settings are for administrators and the stored SMTP password never leaves the server. */
class ApplicationConfigurationSmtpPasswordTest {

    private static final String PASSWORD_KEY = "score.mail.smtp.auth.password";

    private final ScoreUser admin = new ScoreUser(new UserId(BigInteger.ONE), "admin", "Admin",
            "admin@example.com", true, List.of(ScoreRole.ADMINISTRATOR));
    private final ScoreUser endUser = new ScoreUser(new UserId(BigInteger.TEN), "tester", "Tester",
            "tester@example.com", false, List.of(ScoreRole.END_USER));

    private ConfigurationQueryRepository query;
    private ConfigurationCommandRepository command;
    private ApplicationConfigurationQueryService queryService;
    private ApplicationConfigurationCommandService commandService;
    private ConfigurationSecretCodec codec;

    private static ConfigurationSecretCodec codecWithKey() {
        SecretEncryptionProperties properties = new SecretEncryptionProperties();
        properties.setActiveKeyId("primary");
        properties.setKeys(Map.of("primary", Base64.getEncoder().encodeToString(
                "k".repeat(32).getBytes(StandardCharsets.UTF_8))));
        return new ConfigurationSecretCodec(new ApplicationSecretCrypto(properties));
    }

    @BeforeEach
    void setUp() {
        codec = codecWithKey();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        query = mock(ConfigurationQueryRepository.class);
        command = mock(ConfigurationCommandRepository.class);
        when(repositoryFactory.configurationQueryRepository(any())).thenReturn(query);
        when(repositoryFactory.configurationCommandRepository(any())).thenReturn(command);

        queryService = new ApplicationConfigurationQueryService();
        ReflectionTestUtils.setField(queryService, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(queryService, "secretCodec", codec);
        commandService = new ApplicationConfigurationCommandService();
        ReflectionTestUtils.setField(commandService, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(commandService, "secretCodec", codec);
    }

    private ApplicationSettingsInfo settingsWithPassword(String password) {
        SMTPSettingsInfo smtp = new SMTPSettingsInfo();
        smtp.setHost("smtp.example.com");
        smtp.setPort(587);
        smtp.setAuthPassword(password);
        ApplicationSettingsInfo info = new ApplicationSettingsInfo();
        info.setSmtpSettingsInfo(smtp);
        return info;
    }

    @Test
    void aNonAdministratorCannotReadTheSettings() {
        assertThrows(AccessControlException.class, () -> queryService.getApplicationSettingsInfo(endUser));
        verifyNoInteractions(query);
    }

    @Test
    void anAdministratorIsToldThatAPasswordIsStoredButNotWhat() throws Exception {
        when(query.getConfigurationValueByName(PASSWORD_KEY)).thenReturn("s3cret");

        ApplicationSettingsInfo info = queryService.getApplicationSettingsInfo(admin);

        assertTrue(info.getSmtpSettingsInfo().isAuthPasswordSet());
        String json = new ObjectMapper().writeValueAsString(info);
        assertFalse(json.contains("s3cret"), json);
        assertFalse(json.contains("\"authPassword\""), json);
        assertTrue(json.contains("\"authPasswordSet\":true"), json);
    }

    @Test
    void noStoredPasswordIsReportedAsNotSet() {
        when(query.getConfigurationValueByName(PASSWORD_KEY)).thenReturn(null);
        assertFalse(queryService.getApplicationSettingsInfo(admin).getSmtpSettingsInfo().isAuthPasswordSet());

        when(query.getConfigurationValueByName(PASSWORD_KEY)).thenReturn("");
        assertFalse(queryService.getApplicationSettingsInfo(admin).getSmtpSettingsInfo().isAuthPasswordSet());
    }

    @Test
    void theRequestBodyStillCarriesThePasswordButNotTheFlag() throws Exception {
        SMTPSettingsInfo smtp = new ObjectMapper().readValue(
                "{\"authPassword\":\"new\",\"authPasswordSet\":true}", SMTPSettingsInfo.class);

        assertEquals("new", smtp.getAuthPassword());
        assertFalse(smtp.isAuthPasswordSet());
    }

    @Test
    void anUpdateWithoutAPasswordKeepsTheStoredOne() {
        commandService.updateApplicationSettingsInfo(admin, settingsWithPassword(null));

        verify(command).upsertConfiguration(eq("score.mail.smtp.host"), any());
        verify(command, never()).upsertConfiguration(eq(PASSWORD_KEY), any());
    }

    @Test
    void anEmptyPasswordClearsTheStoredOne() {
        commandService.updateApplicationSettingsInfo(admin, settingsWithPassword(""));

        verify(command).upsertConfiguration(PASSWORD_KEY, "");
    }

    @Test
    void aGivenPasswordReplacesTheStoredOne() {
        commandService.updateApplicationSettingsInfo(admin, settingsWithPassword("new"));

        ArgumentCaptor<String> stored = ArgumentCaptor.forClass(String.class);
        verify(command).upsertConfiguration(eq(PASSWORD_KEY), stored.capture());
        assertTrue(stored.getValue().startsWith("enc:v1:"), "stored as an encrypted secret");
        assertFalse(stored.getValue().contains("new"), stored.getValue());
        assertEquals("new", codec.open(PASSWORD_KEY, stored.getValue()));
    }

    @Test
    void aStoredEncryptedPasswordIsReadInTheClearAndStillReportedAsSet() {
        when(query.getConfigurationValueByName(PASSWORD_KEY)).thenReturn(codec.seal(PASSWORD_KEY, "s3cret"));

        assertEquals("s3cret", queryService.getProperty(admin, PASSWORD_KEY));
        assertTrue(queryService.getApplicationSettingsInfo(admin).getSmtpSettingsInfo().isAuthPasswordSet());
    }

    @Test
    void aPasswordStoredBeforeEncryptionIsStillRead() {
        when(query.getConfigurationValueByName(PASSWORD_KEY)).thenReturn("legacy");

        assertEquals("legacy", queryService.getProperty(admin, PASSWORD_KEY));
    }

    @Test
    void aSecretIsNotStoredInTheClearWhenNoApplicationSecretKeyIsConfigured() {
        ReflectionTestUtils.setField(commandService, "secretCodec", new ConfigurationSecretCodec(
                new ApplicationSecretCrypto(new SecretEncryptionProperties())));

        assertThrows(ApplicationSecretUnavailableException.class,
                () -> commandService.updateApplicationSettingsInfo(admin, settingsWithPassword("new")));
        verify(command, never()).upsertConfiguration(eq(PASSWORD_KEY), any());
    }

    @Test
    void anUpdateThatDoesNotChangeASecretNeedsNoApplicationSecretKey() {
        ReflectionTestUtils.setField(commandService, "secretCodec", new ConfigurationSecretCodec(
                new ApplicationSecretCrypto(new SecretEncryptionProperties())));

        commandService.updateApplicationSettingsInfo(admin, settingsWithPassword(null));
        commandService.updateApplicationSettingsInfo(admin, settingsWithPassword(""));

        verify(command).upsertConfiguration(PASSWORD_KEY, "");
    }

    @Test
    void aNonAdministratorCannotUpdateTheSettings() {
        assertThrows(AccessControlException.class,
                () -> commandService.updateApplicationSettingsInfo(endUser, settingsWithPassword("new")));
        verifyNoInteractions(command);
    }

    @Test
    void theOtherSecretsAreKeptClearedOrReplacedLikeThePassword() {
        ApplicationSettingsInfo info = settingsWithPassword(null);
        info.getSmtpSettingsInfo().setOauth2ClientSecret("");
        info.getSmtpSettingsInfo().setOauth2RefreshToken("rt");

        commandService.updateApplicationSettingsInfo(admin, info);

        verify(command).upsertConfiguration("score.mail.smtp.oauth2.client-secret", "");
        ArgumentCaptor<String> refreshToken = ArgumentCaptor.forClass(String.class);
        verify(command).upsertConfiguration(eq("score.mail.smtp.oauth2.refresh-token"), refreshToken.capture());
        assertEquals("rt", codec.open("score.mail.smtp.oauth2.refresh-token", refreshToken.getValue()));
        verify(command, never()).upsertConfiguration(eq(PASSWORD_KEY), any());
    }

    @Test
    void anInvalidFromAddressOrTokenUrlOrTimeoutIsRefusedBeforeAnythingIsStored() {
        ApplicationSettingsInfo badFrom = settingsWithPassword(null);
        badFrom.getSmtpSettingsInfo().setFromAddress("not an address");
        ApplicationSettingsInfo badUrl = settingsWithPassword(null);
        badUrl.getSmtpSettingsInfo().setAuth(true);
        badUrl.getSmtpSettingsInfo().setAuthMethod("OAuth2");
        badUrl.getSmtpSettingsInfo().setOauth2TokenUrl("http://login.example.com/token");
        ApplicationSettingsInfo badTimeout = settingsWithPassword(null);
        badTimeout.getSmtpSettingsInfo().setReadTimeout(-1);

        ApplicationSettingsInfo badPort = settingsWithPassword(null);
        badPort.getSmtpSettingsInfo().setPort(70000);
        ApplicationSettingsInfo badProtocol = settingsWithPassword(null);
        badProtocol.getSmtpSettingsInfo().setSslProtocols("TLSv1.2 TLSv1.5");

        for (ApplicationSettingsInfo info : List.of(badFrom, badUrl, badTimeout, badPort, badProtocol)) {
            assertThrows(IllegalArgumentException.class, () -> commandService.updateApplicationSettingsInfo(admin, info));
        }
        verify(command, never()).upsertConfiguration(any(), any());
    }

    @Test
    void theOtherSecretsNeverLeaveTheServer() throws Exception {
        when(query.getConfigurationValueByName("score.mail.smtp.oauth2.client-secret")).thenReturn("cs3cret");
        when(query.getConfigurationValueByName("score.mail.smtp.oauth2.refresh-token")).thenReturn("rt3cret");

        String json = new ObjectMapper().writeValueAsString(queryService.getApplicationSettingsInfo(admin));

        assertFalse(json.contains("cs3cret") || json.contains("rt3cret"), json);
        assertTrue(json.contains("\"oauth2ClientSecretSet\":true") && json.contains("\"oauth2RefreshTokenSet\":true"), json);
    }
}
