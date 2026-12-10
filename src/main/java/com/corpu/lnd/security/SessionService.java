package com.corpu.lnd.security;

import com.corpu.lnd.entity.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class SessionService {

    private static final String SESSION_KEY = "session:";
    private static final String USER_SESSION_KEY = "user_session:";
    private static final String ACTIVE_USERS_KEY = "active_users";

    private final StringRedisTemplate redis;
    private final Duration ttl;

    public SessionService(StringRedisTemplate redis,
                          @Value("${app.session.ttl-minutes}") long ttlMinutes) {
        this.redis = redis;
        this.ttl = Duration.ofMinutes(ttlMinutes);
    }

    public String create(String nip, Role role) {
        String oldToken = redis.opsForValue().get(USER_SESSION_KEY + nip);
        if (oldToken != null) {
            redis.delete(SESSION_KEY + oldToken);
        }

        String token = UUID.randomUUID().toString();
        String sessionKey = SESSION_KEY + token;
        redis.opsForHash().putAll(sessionKey, Map.of("nip", nip, "role", role.name()));
        redis.expire(sessionKey, ttl);
        redis.opsForValue().set(USER_SESSION_KEY + nip, token, ttl);
        markActive(nip);
        return token;
    }

    public Optional<SessionUser> resolve(String token) {
        String sessionKey = SESSION_KEY + token;
        Map<Object, Object> data = redis.opsForHash().entries(sessionKey);
        if (data.isEmpty()) {
            return Optional.empty();
        }
        String nip = (String) data.get("nip");
        Role role = Role.valueOf((String) data.get("role"));

        redis.expire(sessionKey, ttl);
        redis.expire(USER_SESSION_KEY + nip, ttl);
        markActive(nip);
        return Optional.of(new SessionUser(nip, role));
    }

    public void invalidate(String token, String nip) {
        redis.delete(SESSION_KEY + token);
        String currentToken = redis.opsForValue().get(USER_SESSION_KEY + nip);
        if (token.equals(currentToken)) {
            redis.delete(USER_SESSION_KEY + nip);
            redis.opsForZSet().remove(ACTIVE_USERS_KEY, nip);
        }
    }

    public long countActiveUsers() {
        redis.opsForZSet().removeRangeByScore(ACTIVE_USERS_KEY, 0, System.currentTimeMillis());
        Long count = redis.opsForZSet().zCard(ACTIVE_USERS_KEY);
        return count == null ? 0 : count;
    }

    public long remainingTtlSeconds(String nip) {
        Long seconds = redis.getExpire(USER_SESSION_KEY + nip, TimeUnit.SECONDS);
        return seconds == null ? -2 : seconds;
    }

    public Duration ttl() {
        return ttl;
    }

    private void markActive(String nip) {
        redis.opsForZSet().add(ACTIVE_USERS_KEY, nip, System.currentTimeMillis() + ttl.toMillis());
    }
}