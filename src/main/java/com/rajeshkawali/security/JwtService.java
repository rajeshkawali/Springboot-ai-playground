package com.rajeshkawali.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * Issues and validates HS256 JWTs. If no {@code app.security.jwt.secret} is configured, a
 * random key is generated for the lifetime of this process instead of falling back to a
 * fixed/known value - tokens simply won't survive a restart, which is an acceptable tradeoff
 * for a demo and a strictly safer default than a hardcoded signing key.
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    private final SecretKey key;
    private final Duration expiration;
    private final boolean secretExplicitlyConfigured;

    public JwtService(JwtProperties properties) {
        this.secretExplicitlyConfigured = properties.secret() != null && !properties.secret().isBlank();
        this.key = secretExplicitlyConfigured
                ? Keys.hmacShaKeyFor(resolveKeyBytes(properties.secret()))
                : Keys.secretKeyFor(SignatureAlgorithm.HS256);
        this.expiration = Duration.ofMinutes(properties.expirationMinutes());
        if (!secretExplicitlyConfigured) {
            log.warn("app.security.jwt.secret is not set - generated a random signing key for this run; "
                    + "tokens issued now will fail validation after a restart.");
        }
    }

    public boolean isSecretExplicitlyConfigured() {
        return secretExplicitlyConfigured;
    }

    public String issueToken(String subject) {
        Instant now = Instant.now();
        return Jwts.builder()
                .setSubject(subject)
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(expiration)))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    public String validateAndGetSubject(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(key)
                .build()
                .parseClaimsJws(token)
                .getBody()
                .getSubject();
    }

    private static byte[] resolveKeyBytes(String secret) {
        try {
            return Decoders.BASE64.decode(secret);
        } catch (io.jsonwebtoken.io.DecodingException notBase64) {
            return secret.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}
