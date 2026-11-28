package com.jlearning.core.identity.port;

import com.jlearning.core.identity.domain.User;

import java.time.Instant;

/** Port that issues a signed access token (a JWT in Infrastructure) carrying the user ID and roles. */
public interface TokenIssuer {

    IssuedToken issueAccessToken(User user, Instant issuedAt);

    record IssuedToken(String value, Instant expiresAt) {
    }
}
