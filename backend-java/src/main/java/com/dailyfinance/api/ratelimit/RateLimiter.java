package com.dailyfinance.api.ratelimit;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimiter {

    private static final int PRUNE_ABOVE = 10_000;

    private final Clock clock;
    private final RateLimitProperties properties;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimiter(Clock clock, RateLimitProperties properties) {
        this.clock = clock;
        this.properties = properties;
    }

    public void login(String clientAddress) {
        acquire("login:" + clientAddress, properties.loginRequests(), properties.loginWindow());
    }

    public void register(String clientAddress) {
        acquire("register:" + clientAddress, properties.registerRequests(), properties.registerWindow());
    }

    public void refresh(Long userId) {
        acquire("refresh:" + userId, properties.refreshRequests(), properties.refreshWindow());
    }

    void acquire(String key, int limit, Duration length) {
        Instant now = clock.instant();
        if (windows.size() > PRUNE_ABOVE) {
            windows.values().removeIf(window -> !now.isBefore(window.end()));
        }
        Window window = windows.compute(key, (ignored, current) ->
            current == null || !now.isBefore(current.end()) ? new Window(now.plus(length), 1) : current.next());
        if (window.count() > limit) {
            throw new TooManyRequestsException(Duration.between(now, window.end()));
        }
    }

    private record Window(Instant end, int count) {
        Window next() {
            return new Window(end, count + 1);
        }
    }
}
