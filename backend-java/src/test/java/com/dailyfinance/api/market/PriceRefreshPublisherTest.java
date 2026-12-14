package com.dailyfinance.api.market;

import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PriceRefreshPublisherTest {

    private static Asset asset(String symbol, AssetType type, long userId) {
        return new Asset(symbol, symbol, type, BigDecimal.ONE, BigDecimal.TEN, null, userId);
    }

    @Test
    void sameTickerWithDifferentTypesGetsSeparateMarketSymbols() {
        var symbols = PriceRefreshPublisher.marketSymbols(List.of(
            asset("ETH", AssetType.CRYPTO, 1L),
            asset("ETH", AssetType.STOCK, 2L),
            asset("VTI", AssetType.ETF, 1L),
            asset("SAVINGS", AssetType.CASH, 1L)));

        assertThat(symbols).containsExactly(
            Map.entry("ETH", AssetType.STOCK),
            Map.entry("ETH-USD", AssetType.CRYPTO),
            Map.entry("VTI", AssetType.ETF));
    }
}
