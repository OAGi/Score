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
    void fallsBackToTheLocalAddressWhenNothingIsSet() {
        assertThat(WebBaseUrl.resolve()).isEqualTo("http://localhost:4200");
        assertThat(WebBaseUrl.resolve(null, "", " ")).isEqualTo("http://localhost:4200");
    }

    @Test
    void dropsTheTrailingSlashesSoThatAPathCanBeAppended() {
        assertThat(WebBaseUrl.resolve(" https://a.example.com/score/// ")).isEqualTo("https://a.example.com/score");
    }
}
