package com.jlearning.core.identity.usecase;

import com.jlearning.core.identity.domain.PasswordHash;
import com.jlearning.core.identity.domain.User;
import com.jlearning.core.identity.domain.Username;
import com.jlearning.core.identity.port.PasswordHasher;
import com.jlearning.core.identity.port.TokenIssuer;
import com.jlearning.core.identity.port.UserRepository;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.Strings;
import com.jlearning.core.shared.port.Clock;

import java.time.Instant;
import java.util.Optional;

/**
 * LRN-02: checks local credentials and issues an access token.
 * Wrong username and wrong password produce the same message, and 5 failures in a row lock the
 * account for 15 minutes.
 */
public class LoginHandler {

    public static final String INVALID_CREDENTIALS = "Invalid username or password.";
    public static final String ACCOUNT_LOCKED = "Too many failed sign-in attempts. Try again in 15 minutes.";

    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final TokenIssuer tokenIssuer;
    private final Clock clock;
    private final PasswordHash dummyHash;

    public LoginHandler(UserRepository users, PasswordHasher passwordHasher, TokenIssuer tokenIssuer, Clock clock) {
        this.users = users;
        this.passwordHasher = passwordHasher;
        this.tokenIssuer = tokenIssuer;
        this.clock = clock;
        // Checked against when the username is unknown, so both paths take about the same time.
        this.dummyHash = passwordHasher.hash("timing-equalizer-not-a-real-password");
    }

    public Result<LoginResult> handle(LoginCommand command) {
        if (command == null || Strings.isBlank(command.username()) || command.password() == null
                || command.password().isEmpty()) {
            return Result.unauthorized(INVALID_CREDENTIALS);
        }
        Instant now = clock.now();

        Optional<User> found = Username.problemWith(command.username()).isPresent()
                ? Optional.empty()
                : users.findByUsername(new Username(command.username()));
        if (found.isEmpty()) {
            passwordHasher.matches(command.password(), dummyHash);
            return Result.unauthorized(INVALID_CREDENTIALS);
        }

        User user = found.get();
        if (user.isLocked(now)) {
            return Result.failure(ErrorType.LOCKED, ACCOUNT_LOCKED);
        }
        if (!passwordHasher.matches(command.password(), user.getPasswordHash())) {
            user.recordFailedLogin(now);
            users.save(user);
            return user.isLocked(now)
                    ? Result.failure(ErrorType.LOCKED, ACCOUNT_LOCKED)
                    : Result.unauthorized(INVALID_CREDENTIALS);
        }
        if (!user.isActive()) {
            return Result.unauthorized(INVALID_CREDENTIALS);
        }

        user.recordSuccessfulLogin(now);
        User saved = users.save(user);
        TokenIssuer.IssuedToken token = tokenIssuer.issueAccessToken(saved, now);
        return Result.ok(new LoginResult(token.value(), "Bearer", token.expiresAt(), UserSummary.from(saved)));
    }
}
