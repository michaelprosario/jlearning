package com.jlearning.core.identity.usecase;

import java.time.Instant;

public record LoginResult(String accessToken, String tokenType, Instant expiresAt, UserSummary user) {
}
