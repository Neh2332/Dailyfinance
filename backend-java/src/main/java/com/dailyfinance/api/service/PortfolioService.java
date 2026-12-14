package com.dailyfinance.api.service;

import com.dailyfinance.api.dto.AssetRequest;
import com.dailyfinance.api.dto.AssetResponse;
import com.dailyfinance.api.dto.HistoryPoint;
import com.dailyfinance.api.dto.PortfolioSummary;
import com.dailyfinance.api.dto.PriceSource;
import com.dailyfinance.api.exception.ConflictException;
import com.dailyfinance.api.exception.NotFoundException;
import com.dailyfinance.api.market.PriceRefreshPublisher;
import com.dailyfinance.api.market.Quote;
import com.dailyfinance.api.market.QuoteRepository;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.repository.AssetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.core.exception.SdkException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class PortfolioService {

    static final int HISTORY_DAYS = 30;

    private static final Logger log = LoggerFactory.getLogger(PortfolioService.class);

    private final AssetRepository assetRepository;
    private final QuoteRepository quoteRepository;
    private final Clock clock;

    public PortfolioService(AssetRepository assetRepository, QuoteRepository quoteRepository, Clock clock) {
        this.assetRepository = assetRepository;
        this.quoteRepository = quoteRepository;
        this.clock = clock;
    }

    public PortfolioSummary getPortfolioSummary(Long userId) {
        List<Asset> holdings = assetRepository.findByUserIdOrderBySymbol(userId);
        Optional<Map<String, Quote>> quotes = latestQuotes(holdings);
        List<AssetResponse> assets = value(holdings, quotes.orElse(Map.of()));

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
            history(assets),
            quotes.isPresent()
        );
    }

    public List<AssetResponse> getAllAssets(Long userId) {
        List<Asset> holdings = assetRepository.findByUserIdOrderBySymbol(userId);
        return value(holdings, latestQuotes(holdings).orElse(Map.of()));
    }

    public AssetResponse getAssetById(Long userId, Long id) {
        return respond(findAsset(userId, id));
    }

    public SortedMap<String, AssetType> marketSymbols(Long userId) {
        return PriceRefreshPublisher.marketSymbols(assetRepository.findByUserIdOrderBySymbol(userId));
    }

    @Transactional
    public AssetResponse createAsset(Long userId, AssetRequest request) {
        rejectDuplicate(userId, null, request);
        Asset asset = new Asset(
            request.symbol().toUpperCase(),
            request.name(),
            request.type(),
            request.quantity(),
            request.purchasePrice(),
            request.currentPrice(),
            userId
        );
        return respond(assetRepository.save(asset));
    }

    @Transactional
    public AssetResponse updateAsset(Long userId, Long id, AssetRequest request) {
        Asset asset = findAsset(userId, id);
        rejectDuplicate(userId, id, request);
        asset.setSymbol(request.symbol().toUpperCase());
        asset.setName(request.name());
        asset.setType(request.type());
        asset.setQuantity(request.quantity());
        asset.setPurchasePrice(request.purchasePrice());
        asset.setCurrentPrice(request.currentPrice());
        return respond(assetRepository.save(asset));
    }

    @Transactional
    public void deleteAsset(Long userId, Long id) {
        assetRepository.delete(findAsset(userId, id));
    }

    private void rejectDuplicate(Long userId, Long id, AssetRequest request) {
        String symbol = request.symbol().toUpperCase();
        assetRepository.findByUserIdAndSymbolAndType(userId, symbol, request.type())
            .filter(existing -> !existing.getId().equals(id))
            .ifPresent(existing -> {
                throw new ConflictException("You already hold " + symbol + " as " + request.type()
                    + ". Edit that holding instead.");
            });
    }

    private Asset findAsset(Long userId, Long id) {
        return assetRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new NotFoundException("Asset not found with ID: " + id));
    }

    private AssetResponse respond(Asset asset) {
        return AssetResponse.from(asset, latestQuotes(List.of(asset)).orElse(Map.of()).get(asset.getType().marketSymbol(asset.getSymbol())));
    }

    private Optional<Map<String, Quote>> latestQuotes(List<Asset> holdings) {
        SortedMap<String, AssetType> symbols = PriceRefreshPublisher.marketSymbols(holdings);
        if (symbols.isEmpty()) {
            return Optional.of(Map.of());
        }
        try {
            return Optional.of(quoteRepository.findBySymbols(symbols.keySet()));
        } catch (SdkException e) {
            log.warn("Market data is unavailable, valuing holdings without it: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private static List<AssetResponse> value(List<Asset> holdings, Map<String, Quote> quotes) {
        return holdings.stream()
            .map(asset -> AssetResponse.from(asset, quotes.get(asset.getType().marketSymbol(asset.getSymbol()))))
            .toList();
    }

    private List<HistoryPoint> history(List<AssetResponse> assets) {
        LocalDate today = LocalDate.now(clock);
        LocalDate first = today.minusDays(HISTORY_DAYS - 1L);
        Map<String, NavigableMap<LocalDate, BigDecimal>> closes = closesSince(assets.stream()
            .filter(asset -> asset.priceSource() == PriceSource.MARKET)
            .map(asset -> asset.type().marketSymbol(asset.symbol()))
            .collect(Collectors.toSet()), first);

        List<HistoryPoint> points = new ArrayList<>(HISTORY_DAYS);
        for (LocalDate day = first; !day.isAfter(today); day = day.plusDays(1)) {
            BigDecimal total = BigDecimal.ZERO;
            for (AssetResponse asset : assets) {
                total = total.add(valueOn(day, today, asset, closes.getOrDefault(asset.type().marketSymbol(asset.symbol()), new TreeMap<>())));
            }
            points.add(new HistoryPoint(day.toString(), Money.amount(total)));
        }
        return points;
    }

    private Map<String, NavigableMap<LocalDate, BigDecimal>> closesSince(Set<String> symbols, LocalDate first) {
        Map<String, CompletableFuture<NavigableMap<LocalDate, BigDecimal>>> pending = new HashMap<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            symbols.forEach(symbol ->
                pending.put(symbol, CompletableFuture.supplyAsync(() -> closesSince(symbol, first), executor)));
        }
        Map<String, NavigableMap<LocalDate, BigDecimal>> closes = new HashMap<>();
        pending.forEach((symbol, future) -> closes.put(symbol, future.join()));
        return closes;
    }

    private NavigableMap<LocalDate, BigDecimal> closesSince(String symbol, LocalDate first) {
        try {
            return quoteRepository.findCloses(symbol, first);
        } catch (SdkException e) {
            log.warn("Price history for {} is unavailable: {}", symbol, e.getMessage());
            return new TreeMap<>();
        }
    }

    private static BigDecimal valueOn(LocalDate day, LocalDate today, AssetResponse asset,
                                      NavigableMap<LocalDate, BigDecimal> closes) {
        if (day.equals(today) || closes.isEmpty()) {
            return asset.totalValue();
        }
        Map.Entry<LocalDate, BigDecimal> close = closes.floorEntry(day);
        BigDecimal price = close != null ? close.getValue() : closes.firstEntry().getValue();
        return asset.quantity().multiply(price);
    }

    private static BigDecimal sum(List<AssetResponse> assets, Function<AssetResponse, BigDecimal> field) {
        return assets.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
