package com.dailyfinance.api.service;

import com.dailyfinance.api.dto.AssetRequest;
import com.dailyfinance.api.dto.AssetResponse;
import com.dailyfinance.api.dto.PortfolioSummary;
import com.dailyfinance.api.dto.HistoryPoint;
import com.dailyfinance.api.dto.PriceSource;
import com.dailyfinance.api.exception.NotFoundException;
import com.dailyfinance.api.market.Quote;
import com.dailyfinance.api.market.QuoteRepository;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.repository.AssetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import software.amazon.awssdk.core.exception.SdkClientException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PortfolioServiceTest {

    @Mock
    private AssetRepository assetRepository;

    @Mock
    private QuoteRepository quoteRepository;

    private static final Instant NOW = Instant.parse("2026-12-14T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

    private PortfolioService portfolioService;

    @BeforeEach
    void setUp() {
        portfolioService = new PortfolioService(assetRepository, quoteRepository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Quote quote(String symbol, String price) {
        return new Quote(symbol, AssetType.STOCK, new BigDecimal(price), null, null, null, 0L, NOW);
    }

    private static Asset asset(String symbol, AssetType type, String qty, String cost, String price) {
        return new Asset(symbol, symbol, type, new BigDecimal(qty), new BigDecimal(cost),
            price == null ? null : new BigDecimal(price), 1L);
    }

    @Test
    void summaryTotalsValueProfitAndAllocation() {
        when(assetRepository.findByUserIdOrderBySymbol(1L)).thenReturn(List.of(
            asset("AAPL", AssetType.STOCK, "10", "100", "150"),
            asset("BTC", AssetType.CRYPTO, "1", "2000", "1500")
        ));

        PortfolioSummary summary = portfolioService.getPortfolioSummary(1L);

        assertThat(summary.totalNetWorth()).isEqualByComparingTo("3000");
        assertThat(summary.totalCostBasis()).isEqualByComparingTo("3000");
        assertThat(summary.totalProfitLoss()).isEqualByComparingTo("0");
        assertThat(summary.totalProfitLossPercentage()).isEqualByComparingTo("0");
        assertThat(summary.allocationByType())
            .containsEntry(AssetType.STOCK, new BigDecimal("1500.00"))
            .containsEntry(AssetType.CRYPTO, new BigDecimal("1500.00"));
        assertThat(summary.assets()).hasSize(2);
        assertThat(summary.history()).hasSize(30);
    }

    @Test
    void summaryOfEmptyPortfolioHasNoPercentage() {
        when(assetRepository.findByUserIdOrderBySymbol(1L)).thenReturn(List.of());

        PortfolioSummary summary = portfolioService.getPortfolioSummary(1L);

        assertThat(summary.totalNetWorth()).isEqualByComparingTo("0");
        assertThat(summary.totalProfitLossPercentage()).isNull();
        assertThat(summary.allocationByType()).isEmpty();
    }

    @Test
    void assetResponseComputesGain() {
        AssetResponse response = AssetResponse.from(asset("MSFT", AssetType.STOCK, "4", "50", "75"), null);

        assertThat(response.costBasis()).isEqualByComparingTo("200");
        assertThat(response.totalValue()).isEqualByComparingTo("300");
        assertThat(response.profitLoss()).isEqualByComparingTo("100");
        assertThat(response.profitLossPercentage()).isEqualByComparingTo("50");
    }

    @Test
    void assetResponseComputesLoss() {
        AssetResponse response = AssetResponse.from(asset("ETH", AssetType.CRYPTO, "3", "2000", "1500"), null);

        assertThat(response.profitLoss()).isEqualByComparingTo("-1500");
        assertThat(response.profitLossPercentage()).isEqualByComparingTo("-25");
    }

    @Test
    void assetResponseRoundsMoneyToCents() {
        AssetResponse response = AssetResponse.from(asset("SOL", AssetType.CRYPTO, "0.333", "10.005", "10.015"), null);

        assertThat(response.costBasis()).isEqualTo(new BigDecimal("3.33"));
        assertThat(response.totalValue()).isEqualTo(new BigDecimal("3.33"));
        assertThat(response.profitLossPercentage()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void zeroCostBasisHasNoPercentage() {
        AssetResponse response = AssetResponse.from(asset("GIFT", AssetType.STOCK, "2", "0", "10"), null);

        assertThat(response.profitLoss()).isEqualByComparingTo("20");
        assertThat(response.profitLossPercentage()).isNull();
    }

    @Test
    void missingCurrentPriceFallsBackToPurchasePrice() {
        AssetResponse response = AssetResponse.from(asset("BOND1", AssetType.BOND, "5", "100", null), null);

        assertThat(response.currentPrice()).isEqualByComparingTo("100");
        assertThat(response.profitLoss()).isEqualByComparingTo("0");
    }

    @Test
    void createAssetUppercasesSymbol() {
        when(assetRepository.save(any(Asset.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AssetResponse created = portfolioService.createAsset(1L, new AssetRequest(
            "vti", "Vanguard Total Market", AssetType.ETF, new BigDecimal("2"), new BigDecimal("200"), null));

        assertThat(created.symbol()).isEqualTo("VTI");
    }

    @Test
    void getAssetByIdThrowsWhenMissing() {
        when(assetRepository.findByIdAndUserId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> portfolioService.getAssetById(1L, 99L))
            .isInstanceOf(NotFoundException.class)
            .hasMessageContaining("99");
    }

    @Test
    void deleteAssetThrowsWhenMissing() {
        when(assetRepository.findByIdAndUserId(5L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> portfolioService.deleteAsset(1L, 5L))
            .isInstanceOf(NotFoundException.class);
        verify(assetRepository, never()).delete(any());
    }

    @Test
    void marketQuoteTakesPriorityOverManualPrice() {
        when(assetRepository.findByUserIdOrderBySymbol(1L)).thenReturn(List.of(asset("AAPL", AssetType.STOCK, "10", "100", "150")));
        when(quoteRepository.findBySymbols(Set.of("AAPL"))).thenReturn(Map.of("AAPL", quote("AAPL", "200")));

        AssetResponse aapl = portfolioService.getAllAssets(1L).get(0);

        assertThat(aapl.priceSource()).isEqualTo(PriceSource.MARKET);
        assertThat(aapl.priceUpdatedAt()).isEqualTo(NOW);
        assertThat(aapl.totalValue()).isEqualByComparingTo("2000");
    }

    @Test
    void assetWithoutQuoteOrManualPriceIsValuedAtCost() {
        AssetResponse response = AssetResponse.from(asset("TINY", AssetType.STOCK, "3", "7", null), null);

        assertThat(response.priceSource()).isEqualTo(PriceSource.COST);
        assertThat(response.totalValue()).isEqualByComparingTo("21");
    }

    @Test
    void cashIsNeverLookedUp() {
        when(assetRepository.findByUserIdOrderBySymbol(1L)).thenReturn(List.of(asset("SAVINGS", AssetType.CASH, "500", "1", null)));

        PortfolioSummary summary = portfolioService.getPortfolioSummary(1L);

        assertThat(summary.totalNetWorth()).isEqualByComparingTo("500");
        assertThat(summary.marketDataAvailable()).isTrue();
        verifyNoInteractions(quoteRepository);
    }

    @Test
    void marketOutageFallsBackToStoredPrices() {
        when(assetRepository.findByUserIdOrderBySymbol(1L)).thenReturn(List.of(asset("AAPL", AssetType.STOCK, "10", "100", "150")));
        when(quoteRepository.findBySymbols(anyCollection())).thenThrow(SdkClientException.create("connection refused"));

        PortfolioSummary summary = portfolioService.getPortfolioSummary(1L);

        assertThat(summary.marketDataAvailable()).isFalse();
        assertThat(summary.assets().get(0).priceSource()).isEqualTo(PriceSource.MANUAL);
        assertThat(summary.totalNetWorth()).isEqualByComparingTo("1500");
        assertThat(summary.history()).extracting(HistoryPoint::value).containsOnly(new BigDecimal("1500.00"));
    }

    @Test
    void historyCarriesEachCloseForwardAndEndsAtCurrentValue() {
        when(assetRepository.findByUserIdOrderBySymbol(1L)).thenReturn(List.of(
            asset("AAPL", AssetType.STOCK, "2", "100", null),
            asset("CHECKING", AssetType.CASH, "50", "1", null)
        ));
        when(quoteRepository.findBySymbols(Set.of("AAPL"))).thenReturn(Map.of("AAPL", quote("AAPL", "130")));
        TreeMap<LocalDate, BigDecimal> closes = new TreeMap<>(Map.of(
            LocalDate.of(2026, 11, 20), new BigDecimal("100"),
            LocalDate.of(2026, 12, 1), new BigDecimal("110"),
            LocalDate.of(2026, 12, 10), new BigDecimal("120")
        ));
        when(quoteRepository.findCloses(eq("AAPL"), eq(TODAY.minusDays(29)))).thenReturn(closes);

        List<HistoryPoint> history = portfolioService.getPortfolioSummary(1L).history();

        assertThat(history).hasSize(30);
        assertThat(history.get(0)).isEqualTo(new HistoryPoint("2026-11-15", new BigDecimal("250.00")));
        assertThat(history.get(5)).isEqualTo(new HistoryPoint("2026-11-20", new BigDecimal("250.00")));
        assertThat(history.get(16)).isEqualTo(new HistoryPoint("2026-12-01", new BigDecimal("270.00")));
        assertThat(history.get(28)).isEqualTo(new HistoryPoint("2026-12-13", new BigDecimal("290.00")));
        assertThat(history.get(29)).isEqualTo(new HistoryPoint("2026-12-14", new BigDecimal("310.00")));
    }

    @Test
    void historyOutageKeepsTheSummary() {
        when(assetRepository.findByUserIdOrderBySymbol(1L)).thenReturn(List.of(asset("AAPL", AssetType.STOCK, "1", "100", null)));
        when(quoteRepository.findBySymbols(Set.of("AAPL"))).thenReturn(Map.of("AAPL", quote("AAPL", "120")));
        when(quoteRepository.findCloses(eq("AAPL"), any())).thenThrow(SdkClientException.create("timeout"));

        PortfolioSummary summary = portfolioService.getPortfolioSummary(1L);

        assertThat(summary.history()).extracting(HistoryPoint::value).containsOnly(new BigDecimal("120.00"));
    }

    @Test
    void historyLooksUpEverySymbolAtTheSameTime() {
        when(assetRepository.findByUserIdOrderBySymbol(1L)).thenReturn(List.of(
            asset("AAPL", AssetType.STOCK, "1", "100", null),
            asset("BTC", AssetType.CRYPTO, "1", "100", null)));
        when(quoteRepository.findBySymbols(Set.of("AAPL", "BTC-USD"))).thenReturn(Map.of(
            "AAPL", quote("AAPL", "100"), "BTC-USD", quote("BTC-USD", "100")));
        CountDownLatch bothStarted = new CountDownLatch(2);
        when(quoteRepository.findCloses(any(), any())).thenAnswer(call -> {
            bothStarted.countDown();
            if (!bothStarted.await(5, TimeUnit.SECONDS)) {
                throw SdkClientException.create("history lookups ran one at a time");
            }
            return new TreeMap<>(Map.of(TODAY.minusDays(29), new BigDecimal("50")));
        });

        List<HistoryPoint> history = portfolioService.getPortfolioSummary(1L).history();

        assertThat(history.get(0).value()).isEqualByComparingTo("100.00");
    }
}
