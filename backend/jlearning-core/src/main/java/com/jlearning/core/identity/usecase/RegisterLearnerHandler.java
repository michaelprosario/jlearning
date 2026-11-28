package com.jlearning.core.identity.usecase;

import com.jlearning.core.identity.domain.Role;
import com.jlearning.core.identity.domain.User;
import com.jlearning.core.identity.port.PasswordHasher;
import com.jlearning.core.identity.port.UserRepository;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;

import java.util.Set;

/** LRN-01: registers a learner. New accounts get the {@code LEARNER} role. */
public class RegisterLearnerHandler {

    private final UserRegistrar registrar;

    public RegisterLearnerHandler(UserRepository users, PasswordHasher passwordHasher, IdGenerator ids, Clock clock) {
        this.registrar = new UserRegistrar(users, passwordHasher, ids, clock);
    }

    public Result<UserSummary> handle(RegisterLearnerCommand command) {
        if (command == null) {
            return Result.invalid("command", "Registration details are required.");
        }
        Result<User> registered =
                registrar.register(command.username(), command.email(), command.password(), Set.of(Role.LEARNER));
        return registered.isSuccess()
                ? Result.ok(UserSummary.from(registered.getValue()), "Account created.")
                : registered.castFailure();
    }
}
