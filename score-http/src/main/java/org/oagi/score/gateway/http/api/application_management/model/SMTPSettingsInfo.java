package org.oagi.score.gateway.http.api.application_management.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class SMTPSettingsInfo {

    private String host;
    private int port;
    private boolean auth;
    private boolean sslEnable;
    private boolean startTlsEnable;
    private String authMethod;
    private String authUsername;
    /**
     * The new password of the SMTP authentication. It is accepted on an update and never returned.
     * <ul>
     *   <li>absent or {@code null}: the stored password is kept;</li>
     *   <li>empty: the stored password is cleared;</li>
     *   <li>otherwise: the stored password is replaced.</li>
     * </ul>
     */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String authPassword;

    /** Whether a password is stored. Returned only, so the stored password itself does not leave the server. */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private boolean authPasswordSet;


    /** The address the mail is sent from. Blank: the address of the user who sends it. The user then gets the replies. */
    private String fromAddress;

    /** Timeouts in seconds; 0 or blank uses the default. */
    private int connectionTimeout;
    private int readTimeout;
    private int writeTimeout;

    /** Space-separated TLS protocols, for example {@code TLSv1.2 TLSv1.3}. Blank: the JVM default. */
    private String sslProtocols;
    /** Space-separated hosts whose certificate is trusted without a check, or {@code *}. Blank: certificates are checked. */
    private String sslTrust;
    private boolean checkServerIdentity = true;

    /** OAuth2 (XOAUTH2) authentication; the mailbox is the auth username. */
    private String oauth2AuthorizationUrl;
    private String oauth2TokenUrl;
    private String oauth2ClientId;
    private String oauth2Scope;

    /** Like {@link #authPassword}: absent keeps the stored value, empty clears it, otherwise replaces it. Never returned. */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String oauth2ClientSecret;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private boolean oauth2ClientSecretSet;

    /** Like {@link #oauth2ClientSecret}. Blank refresh token: the client credentials grant is used. */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String oauth2RefreshToken;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private boolean oauth2RefreshTokenSet;

}
