package com.dailyfinance.api.model;

public enum AssetType {
    STOCK, CRYPTO, CASH, ETF, BOND;

    public String marketSymbol(String symbol) {
        return this == CRYPTO ? symbol + "-USD" : symbol;
    }
}
