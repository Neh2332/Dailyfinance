package com.dailyfinance.api.service;

import com.dailyfinance.api.dto.AssetDTO;
import com.dailyfinance.api.dto.PortfolioSummaryDTO;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.repository.AssetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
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

    @Test
    void summaryTotalsValueProfitAndAllocation() {
        Asset stock = new Asset("AAPL", "Apple Inc.", Asset.AssetType.STOCK, 10.0, 100.0, 150.0, "u");
        Asset crypto = new Asset("BTC", "Bitcoin", Asset.AssetType.CRYPTO, 1.0, 2000.0, 1500.0, "u");
        when(assetRepository.findAll()).thenReturn(List.of(stock, crypto));

        PortfolioSummaryDTO summary = portfolioService.getPortfolioSummary();

        assertThat(summary.getTotalNetWorth()).isCloseTo(3000.0, within(0.001));
        assertThat(summary.getTotalProfitLoss()).isCloseTo(0.0, within(0.001));
        assertThat(summary.getTotalProfitLossPercentage()).isCloseTo(0.0, within(0.001));
        assertThat(summary.getAllocationByType())
            .containsEntry("STOCK", 1500.0)
            .containsEntry("CRYPTO", 1500.0);
        assertThat(summary.getAssets()).hasSize(2);
        assertThat(summary.getHistory()).hasSize(30);
    }

    @Test
    void summaryOfEmptyPortfolioIsZero() {
        when(assetRepository.findAll()).thenReturn(List.of());

        PortfolioSummaryDTO summary = portfolioService.getPortfolioSummary();

        assertThat(summary.getTotalNetWorth()).isZero();
        assertThat(summary.getTotalProfitLossPercentage()).isZero();
        assertThat(summary.getAllocationByType()).isEmpty();
    }

    @Test
    void assetDtoComputesProfitLoss() {
        AssetDTO dto = new AssetDTO(1L, "MSFT", "Microsoft", "STOCK", 4.0, 50.0, 75.0);

        assertThat(dto.getTotalValue()).isEqualTo(300.0);
        assertThat(dto.getProfitLoss()).isEqualTo(100.0);
        assertThat(dto.getProfitLossPercentage()).isEqualTo(50.0);
    }

    @Test
    void getAssetByIdThrowsWhenMissing() {
        when(assetRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> portfolioService.getAssetById(99L))
            .isInstanceOf(NoSuchElementException.class)
            .hasMessageContaining("99");
    }

    @Test
    void createAssetRejectsUnknownType() {
        AssetDTO dto = new AssetDTO(null, "X", "Unknown", "NFT", 1.0, 1.0, 1.0);

        assertThatThrownBy(() -> portfolioService.createAsset(dto))
            .isInstanceOf(IllegalArgumentException.class);
        verify(assetRepository, never()).save(any());
    }

    @Test
    void deleteAssetThrowsWhenMissing() {
        when(assetRepository.existsById(5L)).thenReturn(false);

        assertThatThrownBy(() -> portfolioService.deleteAsset(5L))
            .isInstanceOf(NoSuchElementException.class);
        verify(assetRepository, never()).deleteById(any());
    }
}
