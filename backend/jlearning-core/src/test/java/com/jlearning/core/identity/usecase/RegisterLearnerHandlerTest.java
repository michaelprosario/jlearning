package com.jlearning.core.identity.usecase;

import com.jlearning.core.identity.domain.Role;
import com.jlearning.core.identity.domain.User;
import com.jlearning.core.identity.port.UserRepository;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.UniqueConstraintViolationException;
import com.jlearning.core.shared.ValidationError;
import com.jlearning.core.support.FakePasswordHasher;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryUserRepository;
import com.jlearning.core.support.SequentialIds;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RegisterLearnerHandlerTest {

    private InMemoryUserRepository users;
    private RegisterLearnerHandler handler;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        handler = new RegisterLearnerHandler(users, new FakePasswordHasher(), new SequentialIds(),
                new FixedClock(Instant.parse("2026-11-27T10:00:00Z")));
    }

    @Test
    void createsALearnerWithAHashedPassword() {
        Result<UserSummary> result = handler.handle(
                new RegisterLearnerCommand("Alice", "alice@example.com", "a long password"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().username()).isEqualTo("alice");
        assertThat(result.getValue().roles()).containsExactly(Role.LEARNER);

        User saved = users.users.values().iterator().next();
        assertThat(saved.getPasswordHash().value()).isEqualTo("hashed:a long password");
    }

    @Test
    void reportsEveryInvalidFieldAtOnce() {
        Result<UserSummary> result = handler.handle(new RegisterLearnerCommand("a", "nope", "short"));

        assertThat(result.getErrorType()).isEqualTo(ErrorType.VALIDATION);
        assertThat(result.getValidationErrors()).extracting(ValidationError::field)
                .containsExactlyInAnyOrder("username", "email", "password");
        assertThat(users.saves).isZero();
    }

    @Test
    void duplicateUsernameAndEmailNameTheField() {
        handler.handle(new RegisterLearnerCommand("alice", "alice@example.com", "a long password"));

        Result<UserSummary> result = handler.handle(
                new RegisterLearnerCommand("ALICE", "Alice@Example.com", "another long password"));

        assertThat(result.getErrorType()).isEqualTo(ErrorType.VALIDATION);
        assertThat(result.getValidationErrors()).extracting(ValidationError::field)
                .containsExactlyInAnyOrder("username", "email");
        assertThat(users.users).hasSize(1);
    }

    @Test
    void aRaceOnTheUniqueIndexStillReturnsAFieldError() {
        UserRepository racing = mock(UserRepository.class);
        when(racing.save(any())).thenThrow(new UniqueConstraintViolationException("email", null));
        RegisterLearnerHandler racingHandler = new RegisterLearnerHandler(racing, new FakePasswordHasher(),
                new SequentialIds(), new FixedClock(Instant.now()));

        Result<UserSummary> result = racingHandler.handle(
                new RegisterLearnerCommand("bob", "bob@example.com", "a long password"));

        assertThat(result.getValidationErrors()).extracting(ValidationError::field).containsExactly("email");
    }

    @Test
    void nullCommandIsAValidationFailure() {
        assertThat(handler.handle(null).getErrorType()).isEqualTo(ErrorType.VALIDATION);
    }
}
