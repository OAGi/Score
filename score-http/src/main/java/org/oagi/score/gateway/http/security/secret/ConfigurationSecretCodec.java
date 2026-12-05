package org.oagi.score.gateway.http.security.secret;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Base64;

/**
 * Keeps a secret that is stored as a configuration value (the SMTP password, for example) encrypted.
 * <p>
 * A stored secret reads {@code enc:v1:<key ID>:<nonce>:<ciphertext>} (Base64 for the last two). It is bound to the name
 * of its configuration value, so a ciphertext copied to another value does not decrypt. A value without the prefix is
 * a secret that was stored before encryption existed; it is read as it is and is encrypted when it is saved again.
 */
@Component
public class ConfigurationSecretCodec {

    static final String PREFIX = "enc:v1:";
    private static final String CONTEXT_GUID = "score-configuration";
    private static final String CONTEXT_TYPE = "CONFIGURATION_SECRET";

    private final ApplicationSecretCrypto crypto;

    @Autowired
    public ConfigurationSecretCodec(ApplicationSecretCrypto crypto) {
        this.crypto = crypto;
    }

    /**
     * @return the value to store: the encrypted secret, or the value itself when there is nothing to encrypt
     *         (absent or empty, which clears the secret)
     * @throws ApplicationSecretUnavailableException when no application secret key is configured
     */
    public String seal(String name, String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            return plaintext;
        }
        if (!crypto.isConfigured()) {
            throw new ApplicationSecretUnavailableException(
                    "Set SCORE_APP_SECRET_KEY (a Base64-encoded 32-byte key) and restart the server "
                            + "before saving a password, client secret or refresh token.");
        }
        ApplicationSecretCrypto.EncryptedSecret encrypted = crypto.encrypt(plaintext.toCharArray(), context(name));
        Base64.Encoder base64 = Base64.getEncoder();
        return PREFIX + encrypted.keyId() + ":" + base64.encodeToString(encrypted.nonce())
                + ":" + base64.encodeToString(encrypted.ciphertext());
    }

    /** @return the secret in the clear; a value that is not encrypted (absent, empty or stored earlier) as it is */
    public String open(String name, String stored) {
        if (stored == null || !stored.startsWith(PREFIX)) {
            return stored;
        }
        String envelope = stored.substring(PREFIX.length());
        int nonceEnd = envelope.lastIndexOf(':');
        int keyEnd = nonceEnd < 1 ? -1 : envelope.lastIndexOf(':', nonceEnd - 1);
        if (keyEnd < 1) {
            throw new IllegalStateException("The stored value of " + name + " is not a valid encrypted secret.");
        }
        try {
            Base64.Decoder base64 = Base64.getDecoder();
            var encrypted = new ApplicationSecretCrypto.EncryptedSecret(
                    base64.decode(envelope.substring(nonceEnd + 1)),
                    base64.decode(envelope.substring(keyEnd + 1, nonceEnd)),
                    envelope.substring(0, keyEnd), ApplicationSecretCrypto.VERSION);
            return new String(crypto.decrypt(encrypted, context(name)));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("The stored value of " + name + " is not a valid encrypted secret.");
        }
    }

    private static ApplicationSecretCrypto.SecretContext context(String name) {
        return new ApplicationSecretCrypto.SecretContext(CONTEXT_GUID, name, CONTEXT_TYPE);
    }
}
