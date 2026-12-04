package org.oagi.score.gateway.http.api.mail.service;

import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * The requests to transfer the ownership of a BIE, a BIE Package or a core component, kept in Redis for as long as the link
 * in the mail is valid.
 * <p>
 * The link carries only a random token, and the subject, the requester and the owner are what the server stored when it sent the
 * mail. So nobody can word a request of their own, and a link that is changed in any way is no request at all. Redis keeps the
 * hash of the token, not the token. A request does not survive a flush of Redis (a restart of the backend does that): the
 * requester asks again.
 * <p>
 * A request that was answered stays, marked, for the rest of its time, so that the owner it was sent to can be told that it is
 * answered. Only that owner (or an administrator) is told: to anybody else it is a request that is not theirs, as a pending one is.
 */
@Component
public class OwnershipTransferRequestStore {

    static final String KEY_PREFIX = "score:ownership-transfer-request:";
    private static final String ANSWERED = "ANSWERED:";
    private static final int TOKEN_BYTES = 32;

    /**
     * @param subjectType one of {@code BIE}, {@code BIE_PACKAGE}, {@code ACC}, {@code ASCCP}, {@code BCCP} and {@code DT}
     * @param subjectId   the ID of the BIE or the BIE Package, or the manifest ID of the core component
     */
    public record Request(String subjectType, BigInteger subjectId, UserId requesterId, UserId ownerId) {
        private String encode() {
            return String.join(":", subjectType, subjectId.toString(), requesterId.toString(), ownerId.toString());
        }

        private static Optional<Request> decode(String value) {
            String[] parts = value.split(":");
            if (parts.length != 4) {
                return Optional.empty();
            }
            try {
                return Optional.of(new Request(parts[0], new BigInteger(parts[1]),
                        UserId.from(parts[2]), UserId.from(parts[3])));
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
    }

    private final StringRedisTemplate redis;
    private final Duration validity;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public OwnershipTransferRequestStore(RedisConnectionFactory connectionFactory, OwnershipTransferRequestProperties properties) {
        this(new StringRedisTemplate(connectionFactory), properties.getValidity());
    }

    OwnershipTransferRequestStore(StringRedisTemplate redis, Duration validity) {
        if (validity == null || validity.isZero() || validity.isNegative()) {
            throw new IllegalStateException("score.ownership-transfer-request.validity has to be a time that is more than zero, "
                    + "for example P3D (3 days) or PT12H (12 hours).");
        }
        this.redis = redis;
        this.validity = validity;
    }

    /** How long the link in the mail of a request is valid: the time the mail tells. */
    public Duration validity() {
        return validity;
    }

    /** @return the token for the link in the mail, valid for {@link #validity()} */
    public String issue(Request request) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(key(token), request.encode(), validity);
        return token;
    }

    /** @return the request the token was issued for while it waits for an answer, or nothing when the token is unknown, expired or answered */
    public Optional<Request> find(String token) {
        return read(token).filter(value -> !value.startsWith(ANSWERED)).flatMap(Request::decode);
    }

    /** @return the request the token was issued for when it was answered, or nothing */
    public Optional<Request> findAnswered(String token) {
        return read(token).filter(value -> value.startsWith(ANSWERED))
                .flatMap(value -> Request.decode(value.substring(ANSWERED.length())));
    }

    /** Marks the request as answered, once it is done, so its link cannot be used again. */
    public void markAnswered(String token) {
        find(token).ifPresent(request -> redis.opsForValue().set(key(token), ANSWERED + request.encode(), validity));
    }

    private Optional<String> read(String token) {
        if (token == null || token.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(redis.opsForValue().get(key(token)));
    }

    private static String key(String token) {
        try {
            return KEY_PREFIX + HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
