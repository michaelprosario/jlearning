package com.jlearning.core.identity.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");

    private User newUser() {
        return User.register(UUID.randomUUID(), new Username("Alice"), new EmailAddress("Alice@Example.com"),
                new PasswordHash("h"), Set.of(Role.LEARNER), NOW);
    }

    @Test
    void normalizesUsernameAndEmailToLowercase() {
        User user = newUser();
        assertThat(user.getUsername().value()).isEqualTo("alice");
        assertThat(user.getEmail().value()).isEqualTo("alice@example.com");
        assertThat(user.getPasswordChangedAt()).isEqualTo(NOW);
    }

    @Test
    void locksForFifteenMinutesAfterFiveFailuresInARow() {
        User user = newUser();
        for (int i = 0; i < 4; i++) {
            user.recordFailedLogin(NOW);
        }
        assertThat(user.isLocked(NOW)).isFalse();

        user.recordFailedLogin(NOW);

        assertThat(user.isLocked(NOW)).isTrue();
        assertThat(user.isLocked(NOW.plus(Duration.ofMinutes(14)))).isTrue();
        assertThat(user.isLocked(NOW.plus(Duration.ofMinutes(15)))).isFalse();
    }

    @Test
    void successfulLoginResetsTheFailureCount() {
        User user = newUser();
        for (int i = 0; i < 4; i++) {
            user.recordFailedLogin(NOW);
        }
        user.recordSuccessfulLogin(NOW);
        user.recordFailedLogin(NOW);

        assertThat(user.getFailedLoginCount()).isEqualTo(1);
        assertThat(user.isLocked(NOW)).isFalse();
    }

    @Test
    void failureAfterAnExpiredLockoutStartsCountingAgain() {
        User user = newUser();
        for (int i = 0; i < 5; i++) {
            user.recordFailedLogin(NOW);
        }
        Instant later = NOW.plus(Duration.ofMinutes(20));
        user.recordFailedLogin(later);

        assertThat(user.isLocked(later)).isFalse();
        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.getFailedLoginCount()).isEqualTo(1);
    }

    @Test
    void changePasswordRecordsTheChangeTime() {
        User user = newUser();
        Instant later = NOW.plusSeconds(60);
        user.changePassword(new PasswordHash("h2"), later);
        assertThat(user.getPasswordChangedAt()).isEqualTo(later);
        assertThat(user.getPasswordHash().value()).isEqualTo("h2");
    }

    @Test
    void registeringWithoutRolesIsRejected() {
        assertThatThrownBy(() -> User.register(UUID.randomUUID(), new Username("bob"),
                new EmailAddress("bob@example.com"), new PasswordHash("h"), Set.of(), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
