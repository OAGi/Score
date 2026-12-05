package org.oagi.score.gateway.http.security.secret;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConfigurationSecretCodecTest {

    private static ConfigurationSecretCodec codec(String active, Map<String, String> keys) {
        SecretEncryptionProperties properties = new SecretEncryptionProperties();
        properties.setActiveKeyId(active);
        properties.setKeys(keys);
        return new ConfigurationSecretCodec(new ApplicationSecretCrypto(properties));
    }

    private static String key(char value) {
        return Base64.getEncoder().encodeToString(String.valueOf(value).repeat(32).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void sealsASecretAndOpensItAgain() {
        ConfigurationSecretCodec codec = codec("p", Map.of("p", key('a')));

        String sealed = codec.seal("score.mail.smtp.auth.password", "p4ss:word");

        assertThat(sealed).startsWith("enc:v1:p:").doesNotContain("p4ss");
        assertThat(codec.open("score.mail.smtp.auth.password", sealed)).isEqualTo("p4ss:word");
        assertThat(codec.seal("score.mail.smtp.auth.password", "p4ss:word")).isNotEqualTo(sealed);
    }

    @Test
    void aSecretCopiedToAnotherValueDoesNotOpen() {
        ConfigurationSecretCodec codec = codec("p", Map.of("p", key('a')));
        String sealed = codec.seal("score.mail.smtp.auth.password", "secret");

        assertThatThrownBy(() -> codec.open("score.mail.smtp.oauth2.client-secret", sealed))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aValueThatIsNotEncryptedIsLeftAsItIs() {
        ConfigurationSecretCodec codec = codec("p", Map.of("p", key('a')));

        assertThat(codec.open("n", null)).isNull();
        assertThat(codec.open("n", "")).isEmpty();
        assertThat(codec.open("n", "plain")).isEqualTo("plain");
        assertThat(codec.seal("n", null)).isNull();
        assertThat(codec.seal("n", "")).isEmpty();
    }

    @Test
    void anOldKeyStillOpensAfterTheActiveKeyChanges() {
        String sealed = codec("old", Map.of("old", key('a'))).seal("n", "secret");

        ConfigurationSecretCodec rotated = codec("new", Map.of("old", key('a'), "new", key('b')));

        assertThat(rotated.open("n", sealed)).isEqualTo("secret");
        assertThat(rotated.seal("n", "secret")).startsWith("enc:v1:new:");
    }

    @Test
    void sealingNeedsAnApplicationSecretKey() {
        ConfigurationSecretCodec codec = codec("p", Map.of());

        assertThatThrownBy(() -> codec.seal("n", "secret"))
                .isInstanceOf(ApplicationSecretUnavailableException.class)
                .hasMessageContaining("SCORE_APP_SECRET_KEY");
    }

    @Test
    void aDamagedSecretIsRefused() {
        ConfigurationSecretCodec codec = codec("p", Map.of("p", key('a')));
        String sealed = codec.seal("n", "secret");

        assertThatThrownBy(() -> codec.open("n", "enc:v1:broken")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> codec.open("n", sealed.substring(0, sealed.length() - 4) + "AAAA"))
                .isInstanceOf(IllegalStateException.class);
    }
}
