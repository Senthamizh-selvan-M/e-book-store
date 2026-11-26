package com.ebookstore.security;

import com.ebookstore.config.AppProperties;
import com.ebookstore.entity.Role;
import com.ebookstore.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Creates and validates HS256 JWT access tokens. */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final int MIN_SECRET_LENGTH = 32;

    private final SecretKey key;
    private final Duration expiration;
    private final String issuer;
    private final Clock clock;

    public JwtService(AppProperties properties, Clock clock) {
        this.clock = clock;
        this.expiration = Duration.ofMinutes(properties.jwt().expirationMinutes());
        this.issuer = properties.jwt().issuer();
        String secret = properties.jwt().secret();
        if (secret == null || secret.isBlank()) {
            byte[] random = new byte[64];
            new SecureRandom().nextBytes(random);
            this.key = Keys.hmacShaKeyFor(random);
            log.warn("JWT_SECRET is not set: generated a random secret for this run. "
                    + "Tokens will be invalid after a restart. Set JWT_SECRET (min {} chars) for stable tokens.",
                    MIN_SECRET_LENGTH);
        } else if (secret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException("JWT_SECRET must be at least " + MIN_SECRET_LENGTH + " characters long");
        } else {
            this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        }
    }

    public String generateToken(User user) {
        Instant now = Instant.now(clock);
        List<String> roles = user.getRoles().stream().map(r -> r.getName().name()).sorted().toList();
        return Jwts.builder()
                .issuer(issuer)
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("roles", roles)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiration)))
                .signWith(key)
                .compact();
    }

    /**
     * Validates signature, issuer and expiry.
     *
     * @throws JwtException when the token is malformed, tampered with or expired
     */
    public AuthenticatedUser parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .clock(() -> Date.from(Instant.now(clock)))
                .build()
                .parseSignedClaims(token)
                .getPayload();
        try {
            UUID id = UUID.fromString(claims.getSubject());
            @SuppressWarnings("unchecked")
            List<String> roles = claims.get("roles", List.class);
            Set<String> roleSet = roles == null ? Set.of() : roles.stream().collect(Collectors.toUnmodifiableSet());
            return new AuthenticatedUser(id, claims.get("email", String.class), roleSet);
        } catch (IllegalArgumentException e) {
            throw new JwtException("Invalid token subject", e);
        }
    }

    public long expiresInSeconds() {
        return expiration.toSeconds();
    }

    /** Role names of a user, used when seeding and registering. */
    public static Set<String> roleNames(User user) {
        return user.getRoles().stream().map(Role::getName).map(Enum::name).collect(Collectors.toSet());
    }
}
