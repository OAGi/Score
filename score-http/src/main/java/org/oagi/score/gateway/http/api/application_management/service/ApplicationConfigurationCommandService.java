package org.oagi.score.gateway.http.api.application_management.service;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.oagi.score.gateway.http.api.application_management.controller.payload.ApplicationConfigurationChangeRequest;
import org.oagi.score.gateway.http.api.application_management.model.ApplicationSettingsInfo;
import org.oagi.score.gateway.http.api.application_management.model.SMTPSettingsInfo;
import org.oagi.score.gateway.http.api.application_management.repository.ConfigurationCommandRepository;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.filename.FilenameExpressionValidationService;
import org.oagi.score.gateway.http.api.mail.service.SmtpOAuth2TokenClient;
import org.oagi.score.gateway.http.common.model.AccessControlException;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.common.util.StringUtils;
import org.oagi.score.gateway.http.security.secret.ConfigurationSecretCodec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationProperties.*;

/**
 * Performs mutating application-configuration operations.
 * <p>
 * This service owns command-side responsibilities such as writing configuration values,
 * validating admin-submitted filename expressions before persistence,
 * and applying feature-toggle changes.
 */
@Service
@Transactional
public class ApplicationConfigurationCommandService {

    @Autowired
    private RepositoryFactory repositoryFactory;

    @Autowired
    private FilenameExpressionValidationService filenameExpressionValidationService;

    @Autowired
    private ConfigurationSecretCodec secretCodec;

    /**
     * Applies boolean and key-value configuration changes contained in the request.
     *
     * @param requester user performing the update
     * @param request command payload containing one or more configuration changes
     */
    public void changeApplicationConfiguration(ScoreUser requester,
                                               ApplicationConfigurationChangeRequest request) {
        if (!requester.isAdministrator()) {
            throw new AccessControlException(requester);
        }

        var command = repositoryFactory.configurationCommandRepository(requester);

        Boolean tenantEnabled = request.getTenantEnabled();
        if (tenantEnabled != null) {
            command.upsertBooleanConfiguration(TENANT_CONFIG_PARAM_NAME, tenantEnabled);
        }

        Boolean businessTermEnabled = request.getBusinessTermEnabled();
        if (businessTermEnabled != null) {
            command.upsertBooleanConfiguration(BUSINESS_TERM_CONFIG_PARAM_NAME, businessTermEnabled);
        }

        Boolean bieInverseModeEnabled = request.getBieInverseModeEnabled();
        if (bieInverseModeEnabled != null) {
            command.upsertBooleanConfiguration(BIE_INVERSE_MODE_CONFIG_PARAM_NAME, bieInverseModeEnabled);
        }

        Boolean functionsRequiringEmailTransmissionEnabled = request.getFunctionsRequiringEmailTransmissionEnabled();
        if (functionsRequiringEmailTransmissionEnabled != null) {
            command.upsertBooleanConfiguration(FUNCTIONS_REQUIRING_EMAIL_TRANSMISSION_CONFIG_PARAM_NAME,
                    functionsRequiringEmailTransmissionEnabled);
        }

        Boolean browseStandardModeEnabled = request.getBrowseStandardModeEnabled();
        if (browseStandardModeEnabled != null) {
            command.upsertBooleanConfiguration(BROWSE_STANDARD_MODE_CONFIG_PARAM_NAME, browseStandardModeEnabled);
        }

        Map<String, String> keyValueMap = request.getKeyValueMap();
        if (keyValueMap != null && keyValueMap.size() > 0) {
            for (String key : keyValueMap.keySet()) {
                if (StringUtils.hasLength(key)) {
                    command.upsertConfiguration(key, keyValueMap.get(key));
                }
            }
        }
    }

    private static void validateSmtpSettings(SMTPSettingsInfo smtp) {
        if (!trimToEmpty(smtp.getFromAddress()).isEmpty()) {
            try {
                new InternetAddress(smtp.getFromAddress().trim(), true);
            } catch (AddressException e) {
                throw new IllegalArgumentException("The from address is not a valid e-mail address.", e);
            }
        }
        if (smtp.isAuth() && "OAuth2".equals(smtp.getAuthMethod())) {
            SmtpOAuth2TokenClient.requireHttpsUrl(smtp.getOauth2TokenUrl());
            if (!trimToEmpty(smtp.getOauth2AuthorizationUrl()).isEmpty()) {
                SmtpOAuth2TokenClient.requireHttpsUrl(smtp.getOauth2AuthorizationUrl());
            }
        }
        if (!trimToEmpty(smtp.getHost()).isEmpty() && (smtp.getPort() < 1 || smtp.getPort() > 65535)) {
            throw new IllegalArgumentException("The port must be from 1 to 65535.");
        }
        for (String protocol : trimToEmpty(smtp.getSslProtocols()).split("\\s+")) {
            if (!protocol.isEmpty() && !protocol.matches("TLSv1(\\.[0-3])?")) {
                throw new IllegalArgumentException("Unknown TLS protocol: " + protocol);
            }
        }
        if (smtp.getConnectionTimeout() < 0 || smtp.getReadTimeout() < 0 || smtp.getWriteTimeout() < 0) {
            throw new IllegalArgumentException("A timeout cannot be negative.");
        }
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    /** Absent keeps the stored secret; empty clears it; otherwise it is replaced. */
    private void upsertSecret(ConfigurationCommandRepository command, String key, String value) {
        if (value != null) {
            command.upsertConfiguration(key, secretCodec.seal(key, value));
        }
    }

    /** Stores the refresh token that the provider issued when the administrator authorized the SMTP OAuth2 access. */
    public void updateSmtpOAuth2RefreshToken(ScoreUser requester, String refreshToken) {
        if (!requester.hasRole(ScoreRole.ADMINISTRATOR)) {
            throw new AccessControlException(requester);
        }
        upsertSecret(repositoryFactory.configurationCommandRepository(requester),
                "score.mail.smtp.oauth2.refresh-token", refreshToken);
    }

    /**
     * Persists application settings after validating access and filename-expression inputs.
     *
     * @param requester user performing the update
     * @param applicationSettingsInfo settings payload to store
     */
    public void updateApplicationSettingsInfo(ScoreUser requester, ApplicationSettingsInfo applicationSettingsInfo) {
        if (!requester.hasRole(ScoreRole.ADMINISTRATOR)) {
            throw new AccessControlException(requester);
        }

        var command = repositoryFactory.configurationCommandRepository(requester);
        SMTPSettingsInfo smtpSettingsInfo = applicationSettingsInfo.getSmtpSettingsInfo();
        if (smtpSettingsInfo != null) {
            validateSmtpSettings(smtpSettingsInfo);
            command.upsertConfiguration("score.mail.smtp.host", smtpSettingsInfo.getHost());
            command.upsertIntConfiguration("score.mail.smtp.port", smtpSettingsInfo.getPort());
            command.upsertBooleanConfiguration("score.mail.smtp.auth", smtpSettingsInfo.isAuth());
            command.upsertBooleanConfiguration("score.mail.smtp.ssl.enable", smtpSettingsInfo.isSslEnable());
            command.upsertBooleanConfiguration("score.mail.smtp.starttls.enable", smtpSettingsInfo.isStartTlsEnable());
            command.upsertConfiguration("score.mail.smtp.auth.method", smtpSettingsInfo.getAuthMethod());
            command.upsertConfiguration("score.mail.smtp.auth.username", smtpSettingsInfo.getAuthUsername());
            // A secret is never returned, so an update that does not send it keeps the stored one.
            // An empty one clears it, which an authentication method without that secret needs.
            upsertSecret(command, "score.mail.smtp.auth.password", smtpSettingsInfo.getAuthPassword());
            upsertSecret(command, "score.mail.smtp.oauth2.client-secret", smtpSettingsInfo.getOauth2ClientSecret());
            upsertSecret(command, "score.mail.smtp.oauth2.refresh-token", smtpSettingsInfo.getOauth2RefreshToken());

            command.upsertConfiguration("score.mail.smtp.from", trimToEmpty(smtpSettingsInfo.getFromAddress()));
            command.upsertIntConfiguration("score.mail.smtp.connection-timeout", smtpSettingsInfo.getConnectionTimeout());
            command.upsertIntConfiguration("score.mail.smtp.read-timeout", smtpSettingsInfo.getReadTimeout());
            command.upsertIntConfiguration("score.mail.smtp.write-timeout", smtpSettingsInfo.getWriteTimeout());
            command.upsertConfiguration("score.mail.smtp.ssl.protocols", trimToEmpty(smtpSettingsInfo.getSslProtocols()));
            command.upsertConfiguration("score.mail.smtp.ssl.trust", trimToEmpty(smtpSettingsInfo.getSslTrust()));
            command.upsertBooleanConfiguration("score.mail.smtp.ssl.check-server-identity",
                    smtpSettingsInfo.isCheckServerIdentity());
            command.upsertConfiguration("score.mail.smtp.oauth2.authorization-url",
                    trimToEmpty(smtpSettingsInfo.getOauth2AuthorizationUrl()));
            command.upsertConfiguration("score.mail.smtp.oauth2.token-url", trimToEmpty(smtpSettingsInfo.getOauth2TokenUrl()));
            command.upsertConfiguration("score.mail.smtp.oauth2.client-id", trimToEmpty(smtpSettingsInfo.getOauth2ClientId()));
            command.upsertConfiguration("score.mail.smtp.oauth2.scope", trimToEmpty(smtpSettingsInfo.getOauth2Scope()));
        }

        if (applicationSettingsInfo.getBieSchemaFilenameExpression() != null) {
            String bieSchemaFilenameExpression = StringUtils.trim(applicationSettingsInfo.getBieSchemaFilenameExpression());
            String bieSchemaFilenameDuplicateHandlerExpression = StringUtils.trim(
                    applicationSettingsInfo.getBieSchemaFilenameDuplicateHandlerExpression());
            filenameExpressionValidationService.validateBieSchemaExpression(
                    bieSchemaFilenameExpression,
                    bieSchemaFilenameDuplicateHandlerExpression);
            command.upsertConfiguration(
                    BIE_SCHEMA_FILENAME_EXPRESSION_CONFIG_PARAM_NAME,
                    bieSchemaFilenameExpression);
            command.upsertConfiguration(
                    BIE_SCHEMA_FILENAME_DUPLICATE_HANDLER_EXPRESSION_CONFIG_PARAM_NAME,
                    bieSchemaFilenameDuplicateHandlerExpression);
        }

        if (applicationSettingsInfo.getBiePackageSchemaFilenameExpression() != null) {
            String biePackageSchemaFilenameExpression = StringUtils.trim(applicationSettingsInfo.getBiePackageSchemaFilenameExpression());
            String biePackageSchemaFilenameDuplicateHandlerExpression = StringUtils.trim(
                    applicationSettingsInfo.getBiePackageSchemaFilenameDuplicateHandlerExpression());
            filenameExpressionValidationService.validateBiePackageSchemaExpression(
                    biePackageSchemaFilenameExpression,
                    biePackageSchemaFilenameDuplicateHandlerExpression);
            command.upsertConfiguration(
                    BIE_PACKAGE_SCHEMA_FILENAME_EXPRESSION_CONFIG_PARAM_NAME,
                    biePackageSchemaFilenameExpression);
            command.upsertConfiguration(
                    BIE_PACKAGE_SCHEMA_FILENAME_DUPLICATE_HANDLER_EXPRESSION_CONFIG_PARAM_NAME,
                    biePackageSchemaFilenameDuplicateHandlerExpression);
        }
    }

    /**
     * Validates a filename expression pair for the requested target type.
     *
     * @param requester user requesting validation
     * @param type expression target type such as {@code bie-schema} or {@code bie-package-schema}
     * @param expression base filename expression
     * @param duplicateHandlerExpression duplicate filename handler expression
     */
    public void validateFilenameExpression(ScoreUser requester,
                                           String type,
                                           String expression,
                                           String duplicateHandlerExpression) {
        if (!requester.hasRole(ScoreRole.ADMINISTRATOR)) {
            throw new AccessControlException(requester);
        }

        String normalizedType = StringUtils.trim(type).toLowerCase();
        String normalizedExpression = StringUtils.trim(expression);
        String normalizedDuplicateHandlerExpression = StringUtils.trim(duplicateHandlerExpression);
        switch (normalizedType) {
            case "bie-schema":
                filenameExpressionValidationService.validateBieSchemaExpression(
                        normalizedExpression, normalizedDuplicateHandlerExpression);
                break;
            case "bie-package-schema":
                filenameExpressionValidationService.validateBiePackageSchemaExpression(
                        normalizedExpression, normalizedDuplicateHandlerExpression);
                break;
            default:
                throw new IllegalArgumentException("Unregistered type: " + type);
        }
    }

}
