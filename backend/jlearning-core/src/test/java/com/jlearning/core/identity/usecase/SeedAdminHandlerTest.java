package com.jlearning.core.identity.usecase;

import com.jlearning.core.identity.domain.Role;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.FakePasswordHasher;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryUserRepository;
import com.jlearning.core.support.SequentialIds;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class SeedAdminHandlerTest {

    private InMemoryUserRepository users;
    private SeedAdminHandler handler;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        handler = new SeedAdminHandler(users, new FakePasswordHasher(), new SequentialIds(),
                new FixedClock(Instant.parse("2026-11-27T10:00:00Z")));
    }

    @Test
    void createsTheFirstAdmin() {
        Result<SeedAdminResult> result = handler.handle(new SeedAdminCommand("admin", "admin@example.com", "a long password"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().created()).isTrue();
        assertThat(result.getValue().admin().roles()).containsExactlyInAnyOrder(Role.ADMIN, Role.LEARNER);
    }

    @Test
    void isIdempotentOnceAnAdminExists() {
        handler.handle(new SeedAdminCommand("admin", "admin@example.com", "a long password"));

        Result<SeedAdminResult> second = handler.handle(new SeedAdminCommand("other", "other@example.com", "a long password"));

        assertThat(second.isSuccess()).isTrue();
        assertThat(second.getValue().created()).isFalse();
        assertThat(users.users).hasSize(1);
    }

    @Test
    void appliesThePasswordRules() {
        Result<SeedAdminResult> result = handler.handle(new SeedAdminCommand("admin", "admin@example.com", "short"));
        assertThat(result.getErrorType()).isEqualTo(ErrorType.VALIDATION);
        assertThat(users.users).isEmpty();
    }
}
