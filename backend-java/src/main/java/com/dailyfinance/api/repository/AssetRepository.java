package com.dailyfinance.api.repository;

import com.dailyfinance.api.market.MarketHolding;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface AssetRepository extends JpaRepository<Asset, Long> {

    List<Asset> findByUserIdOrderBySymbol(Long userId);

    Optional<Asset> findByIdAndUserId(Long id, Long userId);

    @Query("select distinct new com.dailyfinance.api.market.MarketHolding(a.symbol, a.type) from Asset a "
        + "where a.type <> com.dailyfinance.api.model.AssetType.CASH")
    List<MarketHolding> findMarketHoldings();

    Optional<Asset> findByUserIdAndSymbolAndType(Long userId, String symbol, AssetType type);
}
