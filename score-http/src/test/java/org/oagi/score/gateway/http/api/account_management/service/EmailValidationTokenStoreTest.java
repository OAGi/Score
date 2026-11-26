package org.oagi.score.gateway.http.api.account_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigInteger;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** The token of the link that verifies an e-mail address: random, kept for the time of the link, used once, for one account. */
class EmailValidationTokenStoreTest {

    private static final UserId USER = new UserId(BigInteger.valueOf(7));
    private static final Duration VALIDITY = Duration.ofMinutes(10);

    private final Map<String, String> redis = new HashMap<>();
    private final StringRedisTemplate template = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private EmailValidationTokenStore store;

    @BeforeEach
    void setUp() {
        when(template.opsForValue()).thenReturn(values);
        doAnswer(call -> redis.put(call.getArgument(0), call.getArgument(1))).when(values).set(anyString(), anyString(), any(Duration.class));
        when(values.get(anyString())).thenAnswer(call -> redis.get(call.<String>getArgument(0)));
        when(template.delete(anyString())).thenAnswer(call -> redis.remove(call.<String>getArgument(0)) != null);
        store = new EmailValidationTokenStore(template);
    }

    @Test
    void aTokenIsRandomAndRedisKeepsItsHashForTheTimeOfTheLink() {
        String first = store.issue(USER, "a@example.com", VALIDITY);
        String second = store.issue(new UserId(BigInteger.valueOf(8)), "a@example.com", VALIDITY);

        assertNotEquals(first, second);
        assertTrue(first.length() >= 43, "256 bits: " + first);
        verify(values).set(eq(EmailValidationTokenStore.KEY_PREFIX + "7"), argThat(value -> !value.contains(first) && value.endsWith(":a@example.com")), eq(VALIDITY));
    }

    @Test
    void theTokenOfTheAccountIsUsedOnce() {
        String token = store.issue(USER, "a@example.com", VALIDITY);

        assertTrue(store.consume(USER, "a@example.com", token));
        assertFalse(store.consume(USER, "a@example.com", token), "a second use");
    }

    @Test
    void aWrongTokenAnotherAddressAnotherAccountOrNoTokenIsRefusedAndKeepsTheToken() {
        String token = store.issue(USER, "a@example.com", VALIDITY);

        assertFalse(store.consume(USER, "a@example.com", token + "x"));
        assertFalse(store.consume(USER, "a@example.com", null));
        assertFalse(store.consume(USER, "a@example.com", ""));
        assertFalse(store.consume(USER, "b@example.com", token), "the address was changed since");
        assertFalse(store.consume(new UserId(BigInteger.valueOf(8)), "a@example.com", token));
        assertTrue(store.consume(USER, "a@example.com", token), "none of them used it");
    }

    @Test
    void aNewLinkReplacesTheEarlierOne() {
        String earlier = store.issue(USER, "a@example.com", VALIDITY);
        String later = store.issue(USER, "a@example.com", VALIDITY);

        assertFalse(store.consume(USER, "a@example.com", earlier));
        assertTrue(store.consume(USER, "a@example.com", later));
    }

    @Test
    void aTokenThatRedisDoesNotHaveAnyMoreIsRefused() {
        assertFalse(store.consume(USER, "a@example.com", "expired-or-flushed"));
    }
}
