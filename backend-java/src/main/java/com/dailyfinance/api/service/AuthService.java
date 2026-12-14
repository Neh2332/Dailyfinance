package com.dailyfinance.api.service;

import com.dailyfinance.api.config.JwtProperties;
import com.dailyfinance.api.dto.AuthRequest;
import com.dailyfinance.api.dto.AuthResponse;
import com.dailyfinance.api.exception.ConflictException;
import com.dailyfinance.api.model.User;
import com.dailyfinance.api.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {

    private static final String USERNAME_TAKEN = "Username is already taken";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwtProperties;
    private final Clock clock;
    private final String unknownUserHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtEncoder jwtEncoder, JwtProperties jwtProperties, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.jwtProperties = jwtProperties;
        this.clock = clock;
        this.unknownUserHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AuthResponse register(AuthRequest request) {
        if (userRepository.existsByUsername(User.normalizeUsername(request.username()))) {
            throw new ConflictException(USERNAME_TAKEN);
        }
        try {
            User user = userRepository.saveAndFlush(new User(request.username(), passwordEncoder.encode(request.password())));
            return issueToken(user);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException(USERNAME_TAKEN);
        }
    }

    @Transactional(readOnly = true)
    public AuthResponse login(AuthRequest request) {
        Optional<User> user = userRepository.findByUsername(User.normalizeUsername(request.username()));
        String hash = user.map(User::getPasswordHash).orElse(unknownUserHash);
        if (!passwordEncoder.matches(request.password(), hash) || user.isEmpty()) {
            throw new BadCredentialsException("Invalid username or password");
        }
        return issueToken(user.get());
    }

    private AuthResponse issueToken(User user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(jwtProperties.ttl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(jwtProperties.issuer())
            .subject(user.getId().toString())
            .claim("username", user.getUsername())
            .issuedAt(now)
            .expiresAt(expiresAt)
            .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AuthResponse(token, "Bearer", expiresAt, user.getUsername());
    }
}
