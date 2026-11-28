package com.jlearning.core.support;

import com.jlearning.core.identity.domain.PasswordHash;
import com.jlearning.core.identity.port.PasswordHasher;

public class FakePasswordHasher implements PasswordHasher {

    @Override
    public PasswordHash hash(String rawPassword) {
        return new PasswordHash("hashed:" + rawPassword);
    }

    @Override
    public boolean matches(String rawPassword, PasswordHash hash) {
        return hash.value().equals("hashed:" + rawPassword);
    }
}
