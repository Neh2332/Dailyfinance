package com.dailyfinance.api.dto;

import com.dailyfinance.api.model.AssetType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record PortfolioSummary(
    BigDecimal totalNetWorth,
    BigDecimal totalCostBasis,
    BigDecimal totalProfitLoss,
    BigDecimal totalProfitLossPercentage,
    Map<AssetType, BigDecimal> allocationByType,
    List<AssetResponse> assets,
    List<HistoryPoint> history,
    boolean marketDataAvailable
) {
}
