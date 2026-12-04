package com.jlearning.core.support;

import com.jlearning.core.embedding.port.EmbeddingLock;

import java.util.Optional;

/** A single in-process lock; {@link #held} shows whether a pass holds it. */
public class FakeEmbeddingLock implements EmbeddingLock {

    public boolean held;

    @Override
    public Optional<Lease> tryAcquire() {
        if (held) {
            return Optional.empty();
        }
        held = true;
        return Optional.of(() -> held = false);
    }
}
