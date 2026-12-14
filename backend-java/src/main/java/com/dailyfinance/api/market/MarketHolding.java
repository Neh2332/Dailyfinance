package com.dailyfinance.api.market;

import com.dailyfinance.api.model.AssetType;

public record MarketHolding(String symbol, AssetType type) {
}
