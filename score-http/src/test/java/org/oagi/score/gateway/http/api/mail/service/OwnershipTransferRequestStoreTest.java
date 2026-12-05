package org.oagi.score.gateway.http.api.mail.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.mail.service.OwnershipTransferRequestStore.Request;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigInteger;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** The token of the link of an ownership transfer request: random, and the only thing that says who asks for what. */
class OwnershipTransferRequestStoreTest {

    private static final Request REQUEST = new Request("BIE", BigInteger.valueOf(123),
            new UserId(BigInteger.valueOf(7)), new UserId(BigInteger.valueOf(8)));

    private static final Duration VALIDITY = Duration.ofDays(3);

    private final Map<String, String> redis = new HashMap<>();
    private final StringRedisTemplate template = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private OwnershipTransferRequestStore store;

    @BeforeEach
    void setUp() {
        when(template.opsForValue()).thenReturn(values);
        doAnswer(call -> redis.put(call.getArgument(0), call.getArgument(1)))
                .when(values).set(anyString(), anyString(), any(Duration.class));
        when(values.get(anyString())).thenAnswer(call -> redis.get(call.<String>getArgument(0)));
        when(template.delete(anyString())).thenAnswer(call -> redis.remove(call.<String>getArgument(0)) != null);
        store = new OwnershipTransferRequestStore(template, VALIDITY);
    }

    @Test
    void aTokenIsRandomAndRedisKeepsItsHashForTheTimeOfTheLink() {
        String first = store.issue(REQUEST);
        String second = store.issue(REQUEST);

        assertNotEquals(first, second);
        assertTrue(first.length() >= 43, "256 bits: " + first);
        assertTrue(redis.keySet().stream().noneMatch(key -> key.contains(first)), "only the hash is kept");
        verify(values, times(2)).set(startsWith(OwnershipTransferRequestStore.KEY_PREFIX), eq("BIE:123:7:8"),
                eq(VALIDITY));
    }

    @Test
    void theTokenGivesBackWhatTheServerStoredAndNothingElse() {
        String token = store.issue(REQUEST);

        assertEquals(REQUEST, store.find(token).orElseThrow());
    }

    @Test
    void aChangedUnknownOrEmptyTokenIsNoRequest() {
        String token = store.issue(REQUEST);

        assertTrue(store.find(token + "x").isEmpty());
        assertTrue(store.find(token.substring(1)).isEmpty());
        assertTrue(store.find("").isEmpty());
        assertTrue(store.find(null).isEmpty());
    }

    @Test
    void aRequestThatWasAnsweredWaitsNoMoreButIsKnownAsAnswered() {
        String token = store.issue(REQUEST);

        store.markAnswered(token);

        assertTrue(store.find(token).isEmpty());
        assertEquals(REQUEST, store.findAnswered(token).orElseThrow());
        verify(values).set(startsWith(OwnershipTransferRequestStore.KEY_PREFIX), eq("ANSWERED:BIE:123:7:8"),
                eq(VALIDITY));
    }

    @Test
    void aRequestThatWaitsIsNotAnswered() {
        assertTrue(store.findAnswered(store.issue(REQUEST)).isEmpty());
    }

    @Test
    void aTokenThatIsUnknownOrChangedIsNotMarkedAndIsNotKnownAsAnswered() {
        String token = store.issue(REQUEST);

        store.markAnswered(token + "x");
        store.markAnswered("");
        store.markAnswered(null);

        assertTrue(store.find(token).isPresent());
        assertTrue(store.findAnswered(token + "x").isEmpty());
        assertTrue(store.findAnswered(null).isEmpty());
        assertEquals(1, redis.size());
    }

    @Test
    void aRequestThatWasAnsweredIsMarkedOnceAndStaysAnswered() {
        String token = store.issue(REQUEST);

        store.markAnswered(token);
        store.markAnswered(token);

        assertEquals(REQUEST, store.findAnswered(token).orElseThrow());
        assertTrue(store.find(token).isEmpty());
    }

    @Test
    void aValueThatIsNotARequestIsNoRequest() {
        String token = store.issue(REQUEST);
        redis.replaceAll((key, value) -> "not:a:request");

        assertTrue(store.find(token).isEmpty());
        redis.replaceAll((key, value) -> "ANSWERED:not:a:request");
        assertTrue(store.findAnswered(token).isEmpty());
    }

    @Test
    void theRequestIsKeptForTheTimeThatIsSet() {
        OwnershipTransferRequestStore twelveHours = new OwnershipTransferRequestStore(template, Duration.ofHours(12));

        twelveHours.issue(REQUEST);

        assertEquals(Duration.ofHours(12), twelveHours.validity());
        verify(values).set(startsWith(OwnershipTransferRequestStore.KEY_PREFIX), eq("BIE:123:7:8"), eq(Duration.ofHours(12)));
    }

    @Test
    void theAnsweredMarkIsKeptForTheSameTime() {
        OwnershipTransferRequestStore twelveHours = new OwnershipTransferRequestStore(template, Duration.ofHours(12));
        String token = twelveHours.issue(REQUEST);

        twelveHours.markAnswered(token);

        verify(values).set(startsWith(OwnershipTransferRequestStore.KEY_PREFIX), eq("ANSWERED:BIE:123:7:8"), eq(Duration.ofHours(12)));
    }

    @Test
    void aTimeThatIsNotMoreThanZeroStopsTheStartWithTheReason() {
        for (Duration invalid : new Duration[]{null, Duration.ZERO, Duration.ofHours(-1)}) {
            IllegalStateException e = assertThrows(IllegalStateException.class, () -> new OwnershipTransferRequestStore(template, invalid));

            assertTrue(e.getMessage().contains("score.ownership-transfer-request.validity"), e.getMessage());
        }
    }
}
