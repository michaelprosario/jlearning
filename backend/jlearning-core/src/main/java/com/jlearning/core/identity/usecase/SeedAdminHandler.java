package com.jlearning.core.identity.usecase;

import com.jlearning.core.identity.domain.Role;
import com.jlearning.core.identity.domain.User;
import com.jlearning.core.identity.port.PasswordHasher;
import com.jlearning.core.identity.port.UserRepository;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;

import java.util.Set;

/**
 * NFR-07: seeds one admin account so the first admin can sign in. There is no public admin
 * registration. Idempotent: once any admin exists, later runs change nothing.
 */
public class SeedAdminHandler {

    private final UserRepository users;
    private final UserRegistrar registrar;

    public SeedAdminHandler(UserRepository users, PasswordHasher passwordHasher, IdGenerator ids, Clock clock) {
        this.users = users;
        this.registrar = new UserRegistrar(users, passwordHasher, ids, clock);
    }

    public Result<SeedAdminResult> handle(SeedAdminCommand command) {
        if (users.existsWithRole(Role.ADMIN)) {
            return Result.ok(new SeedAdminResult(false, null), "An admin account already exists.");
        }
        if (command == null) {
            return Result.invalid("command", "Admin seed details are required.");
        }
        // Admins can also use the learner features.
        Result<User> registered = registrar.register(
                command.username(), command.email(), command.password(), Set.of(Role.ADMIN, Role.LEARNER));
        return registered.isSuccess()
                ? Result.ok(new SeedAdminResult(true, UserSummary.from(registered.getValue())), "Admin account created.")
                : registered.castFailure();
    }
}
