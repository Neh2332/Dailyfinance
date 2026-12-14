package com.dailyfinance.api.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtConfigTest {

    private static JwtProperties properties(String secret, boolean allowGenerated) {
        return new JwtProperties(secret, Duration.ofHours(1), "test", allowGenerated);
    }

    @Test
    void missingSecretStopsStartup() {
        assertThatThrownBy(() -> new JwtConfig().jwtSigningKey(properties("", false)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("JWT_SECRET is not set");
    }

    @Test
    void missingSecretGeneratesAKeyWhenAllowed() {
        assertThat(new JwtConfig().jwtSigningKey(properties(null, true)).getEncoded()).hasSize(32);
    }

    @Test
    void shortSecretStopsStartup() {
        assertThatThrownBy(() -> new JwtConfig().jwtSigningKey(properties("too-short", true)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("at least 32 bytes");
    }
}
