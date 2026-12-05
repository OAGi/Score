package org.oagi.score.gateway.http.api.account_management.service;

import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;

/**
 * The random tokens of the links that verify an e-mail address, kept in Redis for as long as a link is valid.
 * <p>
 * The token is the only thing the link carries and only the server knows it, so no account (with or without a password) can make
 * one for itself. One account has one token: asking for a new link replaces the earlier one, and a token is used once. Redis keeps
 * the hash of the token, not the token. A token does not survive a flush of Redis (a restart of the backend does that): the user
 * asks for a new link.
 */
@Component
public class EmailValidationTokenStore {

    static final String KEY_PREFIX = "score:email-validation:";
    private static final int TOKEN_BYTES = 32;

    private final StringRedisTemplate redis;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public EmailValidationTokenStore(RedisConnectionFactory connectionFactory) {
        this(new StringRedisTemplate(connectionFactory));
    }

    EmailValidationTokenStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** @return the token for the link, valid for the time given, for the e-mail address of the account */
    public String issue(UserId userId, String email, Duration validFor) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(key(userId), hash(token) + ":" + email, validFor);
        return token;
    }

    /**
     * Takes the token of the account away when it is the one that was issued, for the e-mail address that the account has now.
     *
     * @return whether the token was valid; it is not valid a second time
     */
    public boolean consume(UserId userId, String email, String token) {
        if (token == null || token.isEmpty() || email == null) {
            return false;
        }
        String stored = redis.opsForValue().get(key(userId));
        if (stored == null) {
            return false;
        }
        String expected = hash(token) + ":" + email;
        // the same time for a wrong token as for a right one
        if (!MessageDigest.isEqual(stored.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8))) {
            return false;
        }
        // the one that takes the key is the one that verifies: a link used twice at once verifies once
        return Boolean.TRUE.equals(redis.delete(key(userId)));
    }

    private static String key(UserId userId) {
        return KEY_PREFIX + userId.value();
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
