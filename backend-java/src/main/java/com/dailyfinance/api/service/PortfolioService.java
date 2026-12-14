package com.dailyfinance.api.service;

import com.dailyfinance.api.dto.AssetRequest;
import com.dailyfinance.api.dto.AssetResponse;
import com.dailyfinance.api.dto.HistoryPoint;
import com.dailyfinance.api.dto.PortfolioSummary;
import com.dailyfinance.api.exception.NotFoundException;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.repository.AssetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class PortfolioService {

    private final AssetRepository assetRepository;

    public PortfolioService(AssetRepository assetRepository) {
        this.assetRepository = assetRepository;
    }

    public PortfolioSummary getPortfolioSummary(Long userId) {
        List<AssetResponse> assets = getAllAssets(userId);

        BigDecimal netWorth = sum(assets, AssetResponse::totalValue);
        BigDecimal costBasis = sum(assets, AssetResponse::costBasis);
        BigDecimal profitLoss = netWorth.subtract(costBasis);

        Map<AssetType, BigDecimal> allocation = assets.stream()
            .collect(Collectors.groupingBy(
                AssetResponse::type,
                () -> new EnumMap<>(AssetType.class),
                Collectors.reducing(BigDecimal.ZERO, AssetResponse::totalValue, BigDecimal::add)
            ));

        return new PortfolioSummary(
            netWorth,
            costBasis,
            profitLoss,
            Money.percentChange(profitLoss, costBasis),
            allocation,
            assets,
            generatePortfolioHistory(netWorth)
        );
    }

    public List<AssetResponse> getAllAssets(Long userId) {
        return assetRepository.findByUserIdOrderBySymbol(userId).stream()
            .map(AssetResponse::from)
            .toList();
    }

    public AssetResponse getAssetById(Long userId, Long id) {
        return AssetResponse.from(findAsset(userId, id));
    }

    @Transactional
    public AssetResponse createAsset(Long userId, AssetRequest request) {
        Asset asset = new Asset(
            request.symbol().toUpperCase(),
            request.name(),
            request.type(),
            request.quantity(),
            request.purchasePrice(),
            request.currentPrice(),
            userId
        );
        return AssetResponse.from(assetRepository.save(asset));
    }

    @Transactional
    public AssetResponse updateAsset(Long userId, Long id, AssetRequest request) {
        Asset asset = findAsset(userId, id);
        asset.setSymbol(request.symbol().toUpperCase());
        asset.setName(request.name());
        asset.setType(request.type());
        asset.setQuantity(request.quantity());
        asset.setPurchasePrice(request.purchasePrice());
        if (request.currentPrice() != null) {
            asset.setCurrentPrice(request.currentPrice());
        }
        return AssetResponse.from(assetRepository.save(asset));
    }

    @Transactional
    public void deleteAsset(Long userId, Long id) {
        assetRepository.delete(findAsset(userId, id));
    }

    private Asset findAsset(Long userId, Long id) {
        return assetRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new NotFoundException("Asset not found with ID: " + id));
    }

    private static BigDecimal sum(List<AssetResponse> assets, Function<AssetResponse, BigDecimal> field) {
        return assets.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<HistoryPoint> generatePortfolioHistory(BigDecimal currentValue) {
        List<HistoryPoint> history = new ArrayList<>();
        Random random = new Random(42);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM dd");

        for (int i = 29; i >= 0; i--) {
            String date = LocalDate.now().minusDays(i).format(formatter);
            double factor = (1.0 + (random.nextDouble() * 0.1 - 0.05)) * (0.85 + (0.15 * (30 - i) / 30.0));
            history.add(new HistoryPoint(date, Money.amount(currentValue.multiply(BigDecimal.valueOf(factor)))));
        }
        return history;
    }
}
