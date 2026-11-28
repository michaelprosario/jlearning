package com.jlearning.core.shared;

import java.util.Objects;
import java.util.UUID;

/**
 * Base type for every domain entity. Identity is a GUID named {@code Id} (rules R1 and R2),
 * created in the domain through {@link com.jlearning.core.shared.port.IdGenerator} (rule R3).
 */
public abstract class Entity {

    @SuppressWarnings("java:S116") // The domain rules require the identity to be named "Id".
    private final UUID Id;

    protected Entity(UUID id) {
        this.Id = Objects.requireNonNull(id, "Id");
    }

    public UUID getId() {
        return Id;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        return Id.equals(((Entity) other).Id);
    }

    @Override
    public int hashCode() {
        return Id.hashCode();
    }
}
