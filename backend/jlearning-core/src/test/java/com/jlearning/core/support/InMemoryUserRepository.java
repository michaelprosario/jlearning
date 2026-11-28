package com.jlearning.core.support;

import com.jlearning.core.identity.domain.EmailAddress;
import com.jlearning.core.identity.domain.Role;
import com.jlearning.core.identity.domain.User;
import com.jlearning.core.identity.domain.Username;
import com.jlearning.core.identity.port.UserRepository;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Simple fake for handler tests; behaves like the real adapter for lookups. */
public class InMemoryUserRepository implements UserRepository {

    public final Map<UUID, User> users = new LinkedHashMap<>();
    public int saves;

    @Override
    public Optional<User> findById(UUID id) {
        return Optional.ofNullable(users.get(id));
    }

    @Override
    public Optional<User> findByUsername(Username username) {
        return users.values().stream().filter(u -> u.getUsername().equals(username)).findFirst();
    }

    @Override
    public boolean existsByUsername(Username username) {
        return findByUsername(username).isPresent();
    }

    @Override
    public boolean existsByEmail(EmailAddress email) {
        return users.values().stream().anyMatch(u -> u.getEmail().equals(email));
    }

    @Override
    public boolean existsWithRole(Role role) {
        return users.values().stream().anyMatch(u -> u.hasRole(role));
    }

    @Override
    public User save(User user) {
        saves++;
        users.put(user.getId(), user);
        return user;
    }
}
