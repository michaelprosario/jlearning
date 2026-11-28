package com.jlearning.core.identity.usecase;

import com.jlearning.core.identity.domain.EmailAddress;
import com.jlearning.core.identity.domain.PasswordPolicy;
import com.jlearning.core.identity.domain.Role;
import com.jlearning.core.identity.domain.User;
import com.jlearning.core.identity.domain.Username;
import com.jlearning.core.identity.port.PasswordHasher;
import com.jlearning.core.identity.port.UserRepository;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.UniqueConstraintViolationException;
import com.jlearning.core.shared.ValidationError;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Validation and creation shared by learner registration and admin seeding. */
final class UserRegistrar {

    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final IdGenerator ids;
    private final Clock clock;

    UserRegistrar(UserRepository users, PasswordHasher passwordHasher, IdGenerator ids, Clock clock) {
        this.users = users;
        this.passwordHasher = passwordHasher;
        this.ids = ids;
        this.clock = clock;
    }

    Result<User> register(String rawUsername, String rawEmail, String rawPassword, Set<Role> roles) {
        List<ValidationError> errors = new ArrayList<>();
        Username.problemWith(rawUsername).ifPresent(m -> errors.add(new ValidationError("username", m)));
        EmailAddress.problemWith(rawEmail).ifPresent(m -> errors.add(new ValidationError("email", m)));
        PasswordPolicy.problemWith(rawPassword).ifPresent(m -> errors.add(new ValidationError("password", m)));
        if (!errors.isEmpty()) {
            return Result.invalid(errors);
        }

        Username username = new Username(rawUsername);
        EmailAddress email = new EmailAddress(rawEmail);
        if (users.existsByUsername(username)) {
            errors.add(new ValidationError("username", "Username is already taken."));
        }
        if (users.existsByEmail(email)) {
            errors.add(new ValidationError("email", "An account with this email already exists."));
        }
        if (!errors.isEmpty()) {
            return Result.invalid(errors);
        }

        User user = User.register(ids.newId(), username, email, passwordHasher.hash(rawPassword), roles, clock.now());
        try {
            return Result.ok(users.save(user));
        } catch (UniqueConstraintViolationException e) {
            // Another request registered the same name or email between our check and the insert.
            return "email".equals(e.getField())
                    ? Result.invalid("email", "An account with this email already exists.")
                    : Result.invalid("username", "Username is already taken.");
        }
    }
}
