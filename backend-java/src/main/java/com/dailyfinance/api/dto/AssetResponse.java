package com.dailyfinance.api.dto;

import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.service.Money;

import java.math.BigDecimal;

public record AssetResponse(
    Long id,
    String symbol,
    String name,
    AssetType type,
    BigDecimal quantity,
    BigDecimal purchasePrice,
    BigDecimal currentPrice,
    BigDecimal costBasis,
    BigDecimal totalValue,
    BigDecimal profitLoss,
    BigDecimal profitLossPercentage
) {

    public static AssetResponse from(Asset asset) {
        BigDecimal price = asset.getCurrentPrice() != null ? asset.getCurrentPrice() : asset.getPurchasePrice();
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
            costBasis,
            totalValue,
            profitLoss,
            Money.percentChange(profitLoss, costBasis)
        );
    }
}
