package com.jlearning.core.identity.port;

import com.jlearning.core.identity.domain.PasswordHash;

/** Port for a strong one-way password hash (BCrypt or Argon2 in Infrastructure). */
public interface PasswordHasher {

    PasswordHash hash(String rawPassword);

    boolean matches(String rawPassword, PasswordHash hash);
}
