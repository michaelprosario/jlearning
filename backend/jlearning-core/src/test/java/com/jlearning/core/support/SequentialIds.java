package com.jlearning.core.support;

import com.jlearning.core.shared.port.IdGenerator;

import java.util.UUID;

public class SequentialIds implements IdGenerator {

    private long next = 1;

    @Override
    public UUID newId() {
        return new UUID(0L, next++);
    }
}
