package com.jlearning.infrastructure.persistence.user;

import com.jlearning.core.identity.domain.EmailAddress;
import com.jlearning.core.identity.domain.Role;
import com.jlearning.core.identity.domain.User;
import com.jlearning.core.identity.domain.Username;
import com.jlearning.core.identity.port.UserRepository;
import com.jlearning.infrastructure.persistence.MongoErrorTranslator;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MongoUserRepository implements UserRepository {

    public static final String USERNAME_INDEX = "ux_users_username";
    public static final String EMAIL_INDEX = "ux_users_email";
    private static final Map<String, String> UNIQUE_FIELDS = Map.of(USERNAME_INDEX, "username", EMAIL_INDEX, "email");

    private final SpringDataUserRepository repository;
    private final UserDocumentMapper mapper;

    public MongoUserRepository(SpringDataUserRepository repository, UserDocumentMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    public Optional<User> findById(UUID id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<User> findByUsername(Username username) {
        return repository.findByUsername(username.value()).map(mapper::toDomain);
    }

    @Override
    public boolean existsByUsername(Username username) {
        return repository.existsByUsername(username.value());
    }

    @Override
    public boolean existsByEmail(EmailAddress email) {
        return repository.existsByEmail(email.value());
    }

    @Override
    public boolean existsWithRole(Role role) {
        return repository.existsByRolesContaining(role);
    }

    @Override
    public User save(User user) {
        return MongoErrorTranslator.translate(UNIQUE_FIELDS,
                () -> mapper.toDomain(repository.save(mapper.toDocument(user))));
    }
}
