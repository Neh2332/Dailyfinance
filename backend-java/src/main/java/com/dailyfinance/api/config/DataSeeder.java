package com.dailyfinance.api.config;

import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.model.User;
import com.dailyfinance.api.repository.AssetRepository;
import com.dailyfinance.api.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.util.List;

@Configuration
@ConditionalOnProperty(name = "dailyfinance.demo.enabled", havingValue = "true")
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Bean
    CommandLineRunner seedDemoUser(DemoProperties demo, UserRepository userRepository,
                                   AssetRepository assetRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            if (demo.password() == null || demo.password().length() < 8) {
                throw new IllegalStateException("DEMO_PASSWORD must be at least 8 characters when the demo user is enabled");
            }
            if (userRepository.existsByUsername(User.normalizeUsername(demo.username()))) {
                return;
            }
            User user = userRepository.save(new User(demo.username(), passwordEncoder.encode(demo.password())));
            Long id = user.getId();
            List<Asset> assets = List.of(
                asset(id, "AAPL", "Apple Inc.", AssetType.STOCK, "15", "142.50"),
                asset(id, "GOOGL", "Alphabet Inc.", AssetType.STOCK, "8", "118.20"),
                asset(id, "MSFT", "Microsoft Corp.", AssetType.STOCK, "12", "310.00"),
                asset(id, "NVDA", "NVIDIA Corp.", AssetType.STOCK, "5", "98.00"),
                asset(id, "BTC", "Bitcoin", AssetType.CRYPTO, "0.5", "42000.00"),
                asset(id, "ETH", "Ethereum", AssetType.CRYPTO, "4", "2200.00"),
                asset(id, "SOL", "Solana", AssetType.CRYPTO, "25", "95.00"),
                asset(id, "SAVINGS", "High-Yield Savings", AssetType.CASH, "15000", "1.00"),
                asset(id, "CHECKING", "Checking Account", AssetType.CASH, "5200", "1.00")
            );
            assetRepository.saveAll(assets);
            log.info("Created demo user '{}' with {} sample assets", demo.username(), assets.size());
        };
    }

    private static Asset asset(Long userId, String symbol, String name, AssetType type,
                               String quantity, String purchasePrice) {
        return new Asset(symbol, name, type, new BigDecimal(quantity), new BigDecimal(purchasePrice), null, userId);
    }
}
