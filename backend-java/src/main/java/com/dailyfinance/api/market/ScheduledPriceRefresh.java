package com.dailyfinance.api.market;

import com.dailyfinance.api.repository.AssetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;

import java.util.List;

@Component
@ConditionalOnProperty(name = "dailyfinance.prices.scheduled-refresh", havingValue = "true")
public class ScheduledPriceRefresh {

    private static final Logger log = LoggerFactory.getLogger(ScheduledPriceRefresh.class);

    private final AssetRepository assetRepository;
    private final PriceRefreshPublisher publisher;

    public ScheduledPriceRefresh(AssetRepository assetRepository, PriceRefreshPublisher publisher) {
        this.assetRepository = assetRepository;
        this.publisher = publisher;
    }

    @Scheduled(initialDelayString = "${dailyfinance.prices.initial-delay:PT5S}",
               fixedDelayString = "${dailyfinance.prices.refresh-interval:PT15M}")
    public void requestRefresh() {
        try {
            List<String> symbols = publisher.publish(PriceRefreshPublisher.marketSymbolsOf(assetRepository.findMarketHoldings()));
            log.info("Requested a price refresh for {} symbols", symbols.size());
        } catch (SdkException e) {
            log.warn("Could not request a price refresh: {}", e.getMessage());
        }
    }
}
