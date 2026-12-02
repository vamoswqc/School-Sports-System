package com.sports.security.service;

import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

@Component
public class LoginRetryLimit {
    private static final int MAX_FAILURES = 5;
    private static final int MAX_TRACKED_KEYS = 10_000;
    private static final Duration WINDOW = Duration.ofMinutes(5);

    private record Attempt(int failures, Instant expiresAt) {}
    private final Map<String, Attempt> attempts = new LinkedHashMap<>(16, 0.75f, true);

    public <T> T authenticate(String address, String username, Supplier<T> login) {
        String key = address + "|" + username.toLowerCase(Locale.ROOT);
        check(key);
        try {
            T result = login.get();
            clear(key);
            return result;
        } catch (BusinessException e) {
            if (e.getCode() == ResultCode.LOGIN_FAILED.getCode()) {
                failure(key);
            }
            throw e;
        }
    }

    private synchronized void check(String key) {
        Attempt attempt = attempts.get(key);
        if (attempt == null) {
            return;
        }
        if (!attempt.expiresAt().isAfter(Instant.now())) {
            attempts.remove(key);
        } else if (attempt.failures() >= MAX_FAILURES) {
            throw new BusinessException(429, "登录失败次数过多，请稍后重试");
        }
    }

    private synchronized void clear(String key) {
        attempts.remove(key);
    }

    private synchronized void failure(String key) {
        Instant now = Instant.now();
        Attempt previous = attempts.get(key);
        if (previous == null || !previous.expiresAt().isAfter(now)) {
            attempts.put(key, new Attempt(1, now.plus(WINDOW)));
        } else {
            attempts.put(key, new Attempt(previous.failures() + 1, previous.expiresAt()));
        }
        if (attempts.size() > MAX_TRACKED_KEYS) {
            attempts.remove(attempts.keySet().iterator().next());
        }
    }
}
