package com.dailyfinance.api.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RateLimiterTest {

    private static final Instant START = Instant.parse("2026-12-14T15:00:00Z");

    private final Clock clock = mock(Clock.class);
    private final RateLimiter limiter = new RateLimiter(clock,
        new RateLimitProperties(2, Duration.ofMinutes(1), 1, Duration.ofHours(1), 1, Duration.ofMinutes(1)));

    @Test
    void blocksRequestsOverTheLimitUntilTheWindowEnds() {
        when(clock.instant()).thenReturn(START);
        limiter.login("10.0.0.1");
        limiter.login("10.0.0.1");

        when(clock.instant()).thenReturn(START.plusSeconds(20));
        assertThatThrownBy(() -> limiter.login("10.0.0.1"))
            .isInstanceOfSatisfying(TooManyRequestsException.class,
                e -> assertThat(e.getRetryAfter()).isEqualTo(Duration.ofSeconds(40)));

        when(clock.instant()).thenReturn(START.plusSeconds(60));
        limiter.login("10.0.0.1");
    }

    @Test
    void keepsSeparateCountsPerClientAndAction() {
        when(clock.instant()).thenReturn(START);
        limiter.register("10.0.0.1");
        limiter.register("10.0.0.2");
        limiter.refresh(1L);
        limiter.refresh(2L);

        assertThatThrownBy(() -> limiter.register("10.0.0.1")).isInstanceOf(TooManyRequestsException.class);
        assertThatThrownBy(() -> limiter.refresh(1L)).isInstanceOf(TooManyRequestsException.class);
    }
}
