package com.dailyfinance.api.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("dailyfinance.rate-limit")
public record RateLimitProperties(
    @DefaultValue("10") int loginRequests,
    @DefaultValue("PT1M") Duration loginWindow,
    @DefaultValue("5") int registerRequests,
    @DefaultValue("PT1H") Duration registerWindow,
    @DefaultValue("2") int refreshRequests,
    @DefaultValue("PT1M") Duration refreshWindow
) {
}
