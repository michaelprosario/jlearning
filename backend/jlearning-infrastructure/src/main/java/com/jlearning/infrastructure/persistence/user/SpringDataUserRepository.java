package com.jlearning.infrastructure.persistence.user;

import com.jlearning.core.identity.domain.Role;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;
import java.util.UUID;

interface SpringDataUserRepository extends MongoRepository<UserDocument, UUID> {

    Optional<UserDocument> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByRolesContaining(Role role);
}
