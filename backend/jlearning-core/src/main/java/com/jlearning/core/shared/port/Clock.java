package com.jlearning.core.shared.port;

import java.time.Instant;

/** Port for the current time, so use cases are deterministic in tests. */
public interface Clock {
    Instant now();
}
