package com.jlearning.core.identity.port;

import com.jlearning.core.identity.domain.EmailAddress;
import com.jlearning.core.identity.domain.Role;
import com.jlearning.core.identity.domain.User;
import com.jlearning.core.identity.domain.Username;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

    Optional<User> findById(UUID id);

    Optional<User> findByUsername(Username username);

    boolean existsByUsername(Username username);

    boolean existsByEmail(EmailAddress email);

    boolean existsWithRole(Role role);

    /**
     * Inserts or updates the user and returns the saved state.
     *
     * @throws com.jlearning.core.shared.UniqueConstraintViolationException when the username or email is taken
     */
    User save(User user);
}
