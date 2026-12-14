package com.dailyfinance.api.service;

import com.dailyfinance.api.config.JwtProperties;
import com.dailyfinance.api.dto.AuthRequest;
import com.dailyfinance.api.exception.ConflictException;
import com.dailyfinance.api.model.User;
import com.dailyfinance.api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private static final AuthRequest DANA = new AuthRequest("Dana", "correct-horse");

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private AuthService authService;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode(anyString())).thenReturn("hash");
        authService = new AuthService(userRepository, passwordEncoder, mock(JwtEncoder.class),
            new JwtProperties("unused", Duration.ofHours(1), "test", false), Clock.systemUTC());
    }

    @Test
    void unknownUsernameStillChecksAPassword() {
        when(userRepository.findByUsername("dana")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(DANA)).isInstanceOf(BadCredentialsException.class);

        verify(passwordEncoder).matches(eq("correct-horse"), eq("hash"));
    }

    @Test
    void registrationThatLosesARaceIsConflict() {
        when(userRepository.existsByUsername("dana")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("uq_users_username"));

        assertThatThrownBy(() -> authService.register(DANA))
            .isInstanceOf(ConflictException.class)
            .hasMessage("Username is already taken");
    }
}
