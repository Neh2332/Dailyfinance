package com.dailyfinance.api;

import com.dailyfinance.api.market.MarketHolding;
import com.dailyfinance.api.market.QuoteRepository;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.model.User;
import com.dailyfinance.api.repository.AssetRepository;
import com.dailyfinance.api.repository.UserRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PostgresMigrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @MockitoBean
    private QuoteRepository quoteRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Test
    void migrationsMatchTheEntitiesAndKeepFullPrecision() {
        User user = userRepository.save(new User("pat", "hash"));
        Asset saved = assetRepository.save(new Asset("BTC", "Bitcoin", AssetType.CRYPTO,
            new BigDecimal("0.12345678"), new BigDecimal("42000.1234"), null, user.getId()));

        Asset loaded = assetRepository.findByIdAndUserId(saved.getId(), user.getId()).orElseThrow();

        assertThat(loaded.getQuantity()).isEqualTo(new BigDecimal("0.12345678"));
        assertThat(loaded.getPurchasePrice()).isEqualTo(new BigDecimal("42000.1234"));
    }

    @Test
    void databaseAllowsOneHoldingPerSymbolAndType() {
        User user = userRepository.save(new User("quinn", "hash"));
        assetRepository.saveAndFlush(new Asset("ETH", "Ethereum", AssetType.CRYPTO, BigDecimal.ONE, BigDecimal.TEN, null, user.getId()));
        assetRepository.saveAndFlush(new Asset("ETH", "Ethan Allen", AssetType.STOCK, BigDecimal.ONE, BigDecimal.TEN, null, user.getId()));

        assertThatThrownBy(() -> assetRepository.saveAndFlush(new Asset("ETH", "Ethereum", AssetType.CRYPTO,
            BigDecimal.ONE, BigDecimal.TEN, null, user.getId())))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void migrationMergesDuplicateHoldingsAtTheirAverageCost() {
        Flyway v2 = Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
            .schemas("merge_check").target("2").load();
        v2.migrate();
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
            POSTGRES.getJdbcUrl() + "&currentSchema=merge_check", POSTGRES.getUsername(), POSTGRES.getPassword()));
        jdbc.update("INSERT INTO users (id, username, password_hash, created_at) VALUES (1, 'sam', 'hash', now())");
        jdbc.update("INSERT INTO assets (symbol, name, type, quantity, purchase_price, user_id) VALUES "
            + "('AAPL', 'Apple', 'STOCK', 10, 100, 1), ('AAPL', 'Apple', 'STOCK', 30, 200, 1), ('AAPL', 'Apple', 'ETF', 1, 5, 1)");

        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
            .schemas("merge_check").load().migrate();

        var rows = jdbc.queryForList("SELECT type, quantity, purchase_price FROM assets ORDER BY type");
        assertThat(rows).hasSize(2);
        assertThat((BigDecimal) rows.get(1).get("quantity")).isEqualByComparingTo("40");
        assertThat((BigDecimal) rows.get(1).get("purchase_price")).isEqualByComparingTo("175.0000");
    }

    @Test
    void marketHoldingsAreDistinctAndSkipCash() {
        User ann = userRepository.save(new User("ann", "hash"));
        User ben = userRepository.save(new User("ben", "hash"));
        for (User user : List.of(ann, ben)) {
            assetRepository.save(new Asset("MSFT", "Microsoft", AssetType.STOCK, BigDecimal.ONE, BigDecimal.TEN, null, user.getId()));
            assetRepository.save(new Asset("RAINYDAY", "Savings", AssetType.CASH, BigDecimal.ONE, BigDecimal.ONE, null, user.getId()));
        }

        List<MarketHolding> holdings = assetRepository.findMarketHoldings();

        assertThat(holdings).contains(new MarketHolding("MSFT", AssetType.STOCK)).doesNotHaveDuplicates();
        assertThat(holdings).extracting(MarketHolding::type).doesNotContain(AssetType.CASH);
    }

    @Test
    void databaseRejectsAssetsWithoutAnOwner() {
        assertThatThrownBy(() -> assetRepository.saveAndFlush(new Asset("AAPL", "Apple", AssetType.STOCK,
            BigDecimal.ONE, BigDecimal.TEN, null, 987654L)))
            .isInstanceOf(DataIntegrityViolationException.class);
    }
}
