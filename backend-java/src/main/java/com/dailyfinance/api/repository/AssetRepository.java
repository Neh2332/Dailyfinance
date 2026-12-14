package com.dailyfinance.api.repository;

import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssetRepository extends JpaRepository<Asset, Long> {

    List<Asset> findByUserIdOrderBySymbol(Long userId);

    Optional<Asset> findByIdAndUserId(Long id, Long userId);

    Optional<Asset> findByUserIdAndSymbolAndType(Long userId, String symbol, AssetType type);
}
