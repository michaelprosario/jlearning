package com.jlearning.core.identity.usecase;

import com.jlearning.core.identity.domain.Role;
import com.jlearning.core.identity.domain.User;

import java.util.Set;
import java.util.UUID;

/** Read model of a user returned by identity use cases. Never includes the password hash. */
public record UserSummary(UUID id, String username, String email, Set<Role> roles) {

    public static UserSummary from(User user) {
        return new UserSummary(user.getId(), user.getUsername().value(), user.getEmail().value(), user.getRoles());
    }
}
