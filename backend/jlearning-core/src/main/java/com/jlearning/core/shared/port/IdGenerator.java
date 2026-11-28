package com.jlearning.core.shared.port;

import java.util.UUID;

/** Port that creates entity identities in the domain (rule R3). Infrastructure uses UUIDv7. */
public interface IdGenerator {
    UUID newId();
}
