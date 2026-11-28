package com.jlearning.core.support;

import com.jlearning.core.ingestion.port.IngestionLock;

import java.util.Optional;

/** A single in-process lock; {@link #held} shows whether a run holds it. */
public class FakeIngestionLock implements IngestionLock {

    public boolean held;
    public int acquisitions;

    @Override
    public Optional<Lease> tryAcquire() {
        if (held) {
            return Optional.empty();
        }
        held = true;
        acquisitions++;
        return Optional.of(() -> held = false);
    }
}
