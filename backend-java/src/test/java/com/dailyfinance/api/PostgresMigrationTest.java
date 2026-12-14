package com.dailyfinance.api;

import com.dailyfinance.api.market.QuoteRepository;
import com.dailyfinance.api.model.Asset;
import com.dailyfinance.api.model.AssetType;
import com.dailyfinance.api.model.User;
import com.dailyfinance.api.repository.AssetRepository;
import com.dailyfinance.api.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;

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
    void databaseRejectsAssetsWithoutAnOwner() {
        assertThatThrownBy(() -> assetRepository.saveAndFlush(new Asset("AAPL", "Apple", AssetType.STOCK,
            BigDecimal.ONE, BigDecimal.TEN, null, 987654L)))
            .isInstanceOf(DataIntegrityViolationException.class);
    }
}
