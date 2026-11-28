package com.jlearning.core.identity.usecase;

import com.jlearning.core.identity.domain.EmailAddress;
import com.jlearning.core.identity.domain.Role;
import com.jlearning.core.identity.domain.User;
import com.jlearning.core.identity.domain.UserStatus;
import com.jlearning.core.identity.domain.Username;
import com.jlearning.core.identity.port.TokenIssuer;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.support.FakePasswordHasher;
import com.jlearning.core.support.FixedClock;
import com.jlearning.core.support.InMemoryUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LoginHandlerTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    private static final String PASSWORD = "a long password";

    private InMemoryUserRepository users;
    private TokenIssuer tokenIssuer;
    private FixedClock clock;
    private LoginHandler handler;
    private User alice;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        tokenIssuer = mock(TokenIssuer.class);
        when(tokenIssuer.issueAccessToken(any(), any()))
                .thenReturn(new TokenIssuer.IssuedToken("jwt-token", NOW.plusSeconds(3600)));
        clock = new FixedClock(NOW);
        FakePasswordHasher hasher = new FakePasswordHasher();
        handler = new LoginHandler(users, hasher, tokenIssuer, clock);
        alice = users.save(User.register(UUID.randomUUID(), new Username("alice"),
                new EmailAddress("alice@example.com"), hasher.hash(PASSWORD), Set.of(Role.LEARNER), NOW));
    }

    @Test
    void validCredentialsReturnASignedToken() {
        Result<LoginResult> result = handler.handle(new LoginCommand("Alice", PASSWORD));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().accessToken()).isEqualTo("jwt-token");
        assertThat(result.getValue().tokenType()).isEqualTo("Bearer");
        assertThat(result.getValue().user().id()).isEqualTo(alice.getId());
        assertThat(result.getValue().user().roles()).containsExactly(Role.LEARNER);
    }

    @Test
    void wrongPasswordAndUnknownUserGiveTheSameGenericMessage() {
        Result<LoginResult> wrongPassword = handler.handle(new LoginCommand("alice", "not the password"));
        Result<LoginResult> unknownUser = handler.handle(new LoginCommand("nobody", PASSWORD));

        assertThat(wrongPassword.getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);
        assertThat(unknownUser.getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);
        assertThat(wrongPassword.getMessages()).isEqualTo(unknownUser.getMessages())
                .containsExactly(LoginHandler.INVALID_CREDENTIALS);
        verify(tokenIssuer, never()).issueAccessToken(any(), any());
    }

    @Test
    void fiveFailuresLockTheAccountEvenForTheRightPassword() {
        for (int i = 0; i < 4; i++) {
            assertThat(handler.handle(new LoginCommand("alice", "wrong password!")).getErrorType())
                    .isEqualTo(ErrorType.UNAUTHORIZED);
        }
        assertThat(handler.handle(new LoginCommand("alice", "wrong password!")).getErrorType())
                .isEqualTo(ErrorType.LOCKED);

        Result<LoginResult> whileLocked = handler.handle(new LoginCommand("alice", PASSWORD));
        assertThat(whileLocked.getErrorType()).isEqualTo(ErrorType.LOCKED);

        clock.advance(Duration.ofMinutes(15));
        assertThat(handler.handle(new LoginCommand("alice", PASSWORD)).isSuccess()).isTrue();
    }

    @Test
    void disabledAccountsCannotSignIn() {
        User disabled = new User(alice.getId(), alice.getUsername(), alice.getEmail(), alice.getPasswordHash(),
                alice.getRoles(), UserStatus.DISABLED, 0, null, NOW, NOW, NOW, 1L);
        users.save(disabled);

        Result<LoginResult> result = handler.handle(new LoginCommand("alice", PASSWORD));

        assertThat(result.getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);
        assertThat(result.getMessages()).containsExactly(LoginHandler.INVALID_CREDENTIALS);
    }

    @Test
    void blankInputIsRejectedWithoutTouchingTheRepository() {
        int savesBefore = users.saves;
        assertThat(handler.handle(new LoginCommand(" ", "")).getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);
        assertThat(handler.handle(null).getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);
        assertThat(users.saves).isEqualTo(savesBefore);
    }
}
