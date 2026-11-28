package com.jlearning.infrastructure.security;

import com.jlearning.core.identity.domain.PasswordHash;
import com.jlearning.core.identity.port.PasswordHasher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/** BCrypt with cost 12. Passwords are only ever stored as this hash (LRN-01). */
@Component
public class BCryptPasswordHasher implements PasswordHasher {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);

    @Override
    public PasswordHash hash(String rawPassword) {
        return new PasswordHash(encoder.encode(rawPassword));
    }

    @Override
    public boolean matches(String rawPassword, PasswordHash hash) {
        if (rawPassword == null || hash == null) {
            return false;
        }
        try {
            return encoder.matches(rawPassword, hash.value());
        } catch (IllegalArgumentException e) {
            // e.g. a password longer than BCrypt's 72-byte limit can never match.
            return false;
        }
    }
}
