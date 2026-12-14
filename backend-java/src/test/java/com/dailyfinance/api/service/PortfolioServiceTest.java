package com.dailyfinance.api.service;

import com.dailyfinance.api.dto.AssetRequest;
import com.dailyfinance.api.dto.AssetResponse;
import com.dailyfinance.api.dto.PortfolioSummary;
import com.dailyfinance.api.exception.NotFoundException;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.repository.AssetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PortfolioServiceTest {

    @Mock
    private AssetRepository assetRepository;

    private PortfolioService portfolioService;

    @BeforeEach
    void setUp() {
        portfolioService = new PortfolioService(assetRepository);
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
        AssetResponse response = AssetResponse.from(asset("MSFT", AssetType.STOCK, "4", "50", "75"));

        assertThat(response.costBasis()).isEqualByComparingTo("200");
        assertThat(response.totalValue()).isEqualByComparingTo("300");
        assertThat(response.profitLoss()).isEqualByComparingTo("100");
        assertThat(response.profitLossPercentage()).isEqualByComparingTo("50");
    }

    @Test
    void assetResponseComputesLoss() {
        AssetResponse response = AssetResponse.from(asset("ETH", AssetType.CRYPTO, "3", "2000", "1500"));

        assertThat(response.profitLoss()).isEqualByComparingTo("-1500");
        assertThat(response.profitLossPercentage()).isEqualByComparingTo("-25");
    }

    @Test
    void assetResponseRoundsMoneyToCents() {
        AssetResponse response = AssetResponse.from(asset("SOL", AssetType.CRYPTO, "0.333", "10.005", "10.015"));

        assertThat(response.costBasis()).isEqualTo(new BigDecimal("3.33"));
        assertThat(response.totalValue()).isEqualTo(new BigDecimal("3.33"));
        assertThat(response.profitLossPercentage()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void zeroCostBasisHasNoPercentage() {
        AssetResponse response = AssetResponse.from(asset("GIFT", AssetType.STOCK, "2", "0", "10"));

        assertThat(response.profitLoss()).isEqualByComparingTo("20");
        assertThat(response.profitLossPercentage()).isNull();
    }

    @Test
    void missingCurrentPriceFallsBackToPurchasePrice() {
        AssetResponse response = AssetResponse.from(asset("BOND1", AssetType.BOND, "5", "100", null));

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
}
