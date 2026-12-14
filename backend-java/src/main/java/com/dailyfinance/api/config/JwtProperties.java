package com.dailyfinance.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("dailyfinance.jwt")
public record JwtProperties(
    String secret,
    @DefaultValue("PT8H") Duration ttl,
    @DefaultValue("daily-finance-api") String issuer,
    boolean allowGeneratedSecret
) {
}
