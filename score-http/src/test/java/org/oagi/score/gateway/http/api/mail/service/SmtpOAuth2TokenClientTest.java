package org.oagi.score.gateway.http.api.mail.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The token request is Spring Security's; this checks what is asked of it, and what is kept and shown. */
class SmtpOAuth2TokenClientTest {

    private record Call(String authorization, String body) {
    }

    private HttpServer server;
    private final List<Call> calls = new ArrayList<>();
    private int status = 200;
    private String responseBody = "{\"access_token\":\"tok-1\",\"token_type\":\"Bearer\",\"expires_in\":3600}";

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", exchange -> {
            calls.add(new Call(exchange.getRequestHeaders().getFirst("Authorization"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/token";
    }

    @Test
    void withoutARefreshTokenTheClientCredentialsGrantIsUsedAndTheTokenIsKeptUntilItExpires() {
        SmtpOAuth2TokenClient client = new SmtpOAuth2TokenClient();

        assertEquals("tok-1", client.getAccessToken(url(), "cid", "sec", null, " a  b ", SmtpTimeouts.DEFAULTS));
        assertEquals("tok-1", client.getAccessToken(url(), "cid", "sec", null, " a  b ", SmtpTimeouts.DEFAULTS));

        assertEquals(1, calls.size());
        assertTrue(calls.get(0).body().contains("grant_type=client_credentials"), calls.get(0).body());
        assertTrue(calls.get(0).body().contains("scope=a+b") || calls.get(0).body().contains("scope=a%20b"), calls.get(0).body());
        assertEquals("Basic " + Base64.getEncoder().encodeToString("cid:sec".getBytes(StandardCharsets.UTF_8)),
                calls.get(0).authorization());
    }

    @Test
    void aRefreshTokenUsesTheRefreshTokenGrant() {
        String token = new SmtpOAuth2TokenClient().getAccessToken(url(), "cid", "sec", "r-1", null, SmtpTimeouts.DEFAULTS);

        assertEquals("tok-1", token);
        assertTrue(calls.get(0).body().contains("grant_type=refresh_token"), calls.get(0).body());
        assertTrue(calls.get(0).body().contains("refresh_token=r-1"), calls.get(0).body());
    }

    @Test
    void theCodeIsTradedForTheRefreshTokenWithThePkceVerifier() {
        responseBody = "{\"access_token\":\"a\",\"token_type\":\"Bearer\",\"expires_in\":3600,\"refresh_token\":\"refresh-1\"}";

        String refreshToken = new SmtpOAuth2TokenClient().exchangeAuthorizationCode("https://login.example.com/authorize",
                url(), "cid", "sec", "a b", "https://cc.example.com/page", "the-code", "st", "the-verifier", SmtpTimeouts.DEFAULTS);

        assertEquals("refresh-1", refreshToken);
        String body = calls.get(0).body();
        assertTrue(body.contains("grant_type=authorization_code"), body);
        assertTrue(body.contains("code=the-code"), body);
        assertTrue(body.contains("code_verifier=the-verifier"), body);
        assertTrue(body.contains("redirect_uri=https%3A%2F%2Fcc.example.com%2Fpage"), body);
        assertTrue(calls.get(0).authorization().startsWith("Basic "));
    }

    @Test
    void aProviderThatIssuesNoRefreshTokenIsReportedWithWhatToDo() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> new SmtpOAuth2TokenClient()
                .exchangeAuthorizationCode("https://login.example.com/authorize", url(), "cid", "sec", null,
                        "https://cc.example.com/page", "c", "s", "v", SmtpTimeouts.DEFAULTS));

        assertTrue(e.getMessage().contains("refresh token"), e.getMessage());
    }

    @Test
    void anotherSettingGetsAnotherToken() {
        SmtpOAuth2TokenClient client = new SmtpOAuth2TokenClient();

        client.getAccessToken(url(), "cid", "sec", null, null, SmtpTimeouts.DEFAULTS);
        client.getAccessToken(url(), "other", "sec", null, null, SmtpTimeouts.DEFAULTS);

        assertEquals(2, calls.size());
    }

    @Test
    void anExpiredTokenIsAskedForAgain() {
        responseBody = "{\"access_token\":\"tok-1\",\"token_type\":\"Bearer\",\"expires_in\":30}";
        SmtpOAuth2TokenClient client = new SmtpOAuth2TokenClient();

        client.getAccessToken(url(), "cid", "sec", null, null, SmtpTimeouts.DEFAULTS);
        client.getAccessToken(url(), "cid", "sec", null, null, SmtpTimeouts.DEFAULTS);

        assertEquals(2, calls.size());
    }

    @Test
    void aRefusalShowsOnlyTheErrorCode() {
        status = 400;
        responseBody = "{\"error\":\"invalid_grant\",\"error_description\":\"secret-detail\"}";

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new SmtpOAuth2TokenClient().getAccessToken(url(), "cid", "sec", "r-1", null, SmtpTimeouts.DEFAULTS));

        assertTrue(e.getMessage().contains("invalid_grant"), e.getMessage());
        assertFalse(e.getMessage().contains("secret-detail"), e.getMessage());
    }

    @Test
    void anUnresponsiveTokenEndpointIsGivenUpOnAfterTheReadTimeoutOfTheSettings() throws Exception {
        server.removeContext("/token");
        server.createContext("/token", exchange -> {
            try {
                Thread.sleep(2500);
            } catch (InterruptedException ignored) {
            }
            exchange.close();
        });
        SmtpTimeouts oneSecond = new SmtpTimeouts(1, 1, 1);

        long start = System.nanoTime();
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new SmtpOAuth2TokenClient().getAccessToken(url(), "cid", "sec", null, null, oneSecond));

        assertTrue(e.getMessage().contains("cannot be reached"), e.getMessage());
        assertTrue((System.nanoTime() - start) / 1_000_000 < 2000, "It waited for the server instead of the timeout.");
    }

    @Test
    void theTokenEndpointMustBeHttps() {
        assertDoesNotThrow(() -> SmtpOAuth2TokenClient.requireHttpsUrl("https://login.example.com/token"));
        for (String url : new String[]{null, "", "http://login.example.com/token", "ftp://x", "not a url", "https:///x"}) {
            assertThrows(IllegalArgumentException.class, () -> SmtpOAuth2TokenClient.requireHttpsUrl(url), url);
        }
    }

    @Test
    void theTokenUrlAndTheClientIdAreRequired() {
        SmtpOAuth2TokenClient client = new SmtpOAuth2TokenClient();
        assertThrows(IllegalStateException.class, () -> client.getAccessToken("", "cid", null, null, null, SmtpTimeouts.DEFAULTS));
        assertThrows(IllegalStateException.class, () -> client.getAccessToken("https://x", " ", null, null, null, SmtpTimeouts.DEFAULTS));
    }
}
