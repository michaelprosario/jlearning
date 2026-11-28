package com.jlearning.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Settings for the platform's own JWTs (decision D3).
 *
 * @param secret         HMAC-SHA256 key, at least 32 bytes. Must come from the environment in production.
 * @param issuer         {@code iss} claim written and required on every token
 * @param accessTokenTtl lifetime of an access token
 */
@ConfigurationProperties(prefix = "jlearning.security.jwt")
public record JwtProperties(String secret, String issuer, Duration accessTokenTtl) {

    public JwtProperties {
        if (secret == null || secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("jlearning.security.jwt.secret must be at least 32 bytes");
        }
        issuer = issuer == null || issuer.isBlank() ? "jlearning" : issuer;
        accessTokenTtl = accessTokenTtl == null ? Duration.ofHours(1) : accessTokenTtl;
    }
}
