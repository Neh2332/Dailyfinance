package com.dailyfinance.api.dto;

import com.dailyfinance.api.market.Quote;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.service.Money;

import java.math.BigDecimal;
import java.time.Instant;

public record AssetResponse(
    Long id,
    String symbol,
    String name,
    AssetType type,
    BigDecimal quantity,
    BigDecimal purchasePrice,
    BigDecimal currentPrice,
    PriceSource priceSource,
    Instant priceUpdatedAt,
    BigDecimal costBasis,
    BigDecimal totalValue,
    BigDecimal profitLoss,
    BigDecimal profitLossPercentage
) {

    public static AssetResponse from(Asset asset, Quote quote) {
        BigDecimal price;
        PriceSource source;
        Instant updatedAt = null;
        if (quote != null && asset.getType() != AssetType.CASH) {
            price = quote.price();
            source = PriceSource.MARKET;
            updatedAt = quote.updatedAt();
        } else if (asset.getCurrentPrice() != null) {
            price = asset.getCurrentPrice();
            source = PriceSource.MANUAL;
        } else {
            price = asset.getPurchasePrice();
            source = PriceSource.COST;
        }
        BigDecimal costBasis = Money.amount(asset.getQuantity().multiply(asset.getPurchasePrice()));
        BigDecimal totalValue = Money.amount(asset.getQuantity().multiply(price));
        BigDecimal profitLoss = totalValue.subtract(costBasis);
        return new AssetResponse(
            asset.getId(),
            asset.getSymbol(),
            asset.getName(),
            asset.getType(),
            asset.getQuantity(),
            asset.getPurchasePrice(),
            price,
            source,
            updatedAt,
            costBasis,
            totalValue,
            profitLoss,
            Money.percentChange(profitLoss, costBasis)
        );
    }
}
