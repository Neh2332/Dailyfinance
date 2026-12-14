package com.dailyfinance.api.config;

import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.repository.AssetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.util.List;

@Configuration
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Bean
    CommandLineRunner seedDatabase(AssetRepository assetRepository) {
        return args -> {
            if (assetRepository.count() > 0) {
                return;
            }
            List<Asset> assets = List.of(
                asset("AAPL", "Apple Inc.", AssetType.STOCK, "15", "142.50", "189.84"),
                asset("GOOGL", "Alphabet Inc.", AssetType.STOCK, "8", "118.20", "141.80"),
                asset("MSFT", "Microsoft Corp.", AssetType.STOCK, "12", "310.00", "378.91"),
                asset("NVDA", "NVIDIA Corp.", AssetType.STOCK, "5", "450.00", "824.18"),
                asset("BTC", "Bitcoin", AssetType.CRYPTO, "0.5", "42000.00", "67240.50"),
                asset("ETH", "Ethereum", AssetType.CRYPTO, "4", "2200.00", "3245.30"),
                asset("SOL", "Solana", AssetType.CRYPTO, "25", "95.00", "142.75"),
                asset("SAVINGS", "High-Yield Savings", AssetType.CASH, "1", "15000.00", "15000.00"),
                asset("CHECKING", "Checking Account", AssetType.CASH, "1", "5200.00", "5200.00")
            );
            assetRepository.saveAll(assets);
            log.info("Seeded database with {} sample assets", assets.size());
        };
    }

    private static Asset asset(String symbol, String name, AssetType type,
                               String quantity, String purchasePrice, String currentPrice) {
        return new Asset(symbol, name, type, new BigDecimal(quantity), new BigDecimal(purchasePrice),
            new BigDecimal(currentPrice), "default-user");
    }
}
