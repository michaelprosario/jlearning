package com.jlearning.core.identity.usecase;

import java.util.UUID;

/** LRN-02: end the current session. */
public record LogoutCommand(UUID userId) {
}
