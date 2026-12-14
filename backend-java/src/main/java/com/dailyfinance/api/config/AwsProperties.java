package com.dailyfinance.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("dailyfinance.aws")
public record AwsProperties(
    String endpoint,
    @DefaultValue("us-east-1") String region,
    String pricesTable,
    String historyTable,
    String priceRequestsQueue
) {

    public boolean usesLocalEndpoint() {
        return endpoint != null && !endpoint.isBlank();
    }
}
