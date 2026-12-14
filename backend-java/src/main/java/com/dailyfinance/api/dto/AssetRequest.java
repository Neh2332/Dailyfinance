package com.dailyfinance.api.dto;

import com.dailyfinance.api.model.AssetType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AssetRequest(
    @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9.\\-]+", message = "must be letters, digits, dots or dashes")
    String symbol,
    @NotBlank @Size(max = 100)
    String name,
    @NotNull
    AssetType type,
    @NotNull @Positive
    BigDecimal quantity,
    @NotNull @PositiveOrZero
    BigDecimal purchasePrice,
    @PositiveOrZero
    BigDecimal currentPrice
) {
}
