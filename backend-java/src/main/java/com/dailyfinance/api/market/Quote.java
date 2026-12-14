package com.dailyfinance.api.market;

import com.dailyfinance.api.model.AssetType;

import java.math.BigDecimal;
import java.time.Instant;

public record Quote(
    String symbol,
    AssetType type,
    BigDecimal price,
    BigDecimal previousClose,
    BigDecimal change,
    BigDecimal changePercent,
    long volume,
    Instant updatedAt
) {
}
