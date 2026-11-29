package org.oagi.score.gateway.http.configuration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebBaseUrlTest {

    @Test
    void usesTheFirstSettingThatIsSet() {
        assertThat(WebBaseUrl.resolve("https://a.example.com", "https://b.example.com")).isEqualTo("https://a.example.com");
        assertThat(WebBaseUrl.resolve("", "https://b.example.com")).isEqualTo("https://b.example.com");
        assertThat(WebBaseUrl.resolve(null, "  ", "https://c.example.com")).isEqualTo("https://c.example.com");
    }

    @Test
    void isEmptyWhenNothingIsSet() {
        assertThat(WebBaseUrl.resolve()).isEmpty();
        assertThat(WebBaseUrl.resolve(null, "", " ")).isEmpty();
    }

    @Test
    void dropsTheTrailingSlashesSoThatAPathCanBeAppended() {
        assertThat(WebBaseUrl.resolve(" https://a.example.com/score/// ")).isEqualTo("https://a.example.com/score");
    }

    @Test
    void isConfiguredWhenAnyCandidateIsSet() {
        assertThat(WebBaseUrl.isConfigured()).isFalse();
        assertThat(WebBaseUrl.isConfigured(null, "", " ")).isFalse();
        assertThat(WebBaseUrl.isConfigured("/", "///", " / ")).isFalse();
        assertThat(WebBaseUrl.isConfigured(null, "https://a.example.com")).isTrue();
    }

    @Test
    void skipsSlashOnlyCandidates() {
        assertThat(WebBaseUrl.resolve("/", "///")).isEmpty();
        assertThat(WebBaseUrl.resolve("/", "https://b.example.com/")).isEqualTo("https://b.example.com");
    }
}
