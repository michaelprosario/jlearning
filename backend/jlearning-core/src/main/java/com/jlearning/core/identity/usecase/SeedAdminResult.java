package com.jlearning.core.identity.usecase;

/** {@code created} is false when an admin already existed and nothing was changed. */
public record SeedAdminResult(boolean created, UserSummary admin) {
}
