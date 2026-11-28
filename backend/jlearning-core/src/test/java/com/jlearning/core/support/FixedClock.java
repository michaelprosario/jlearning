package com.jlearning.core.support;

import com.jlearning.core.shared.port.Clock;

import java.time.Duration;
import java.time.Instant;

public class FixedClock implements Clock {

    private Instant now;

    public FixedClock(Instant now) {
        this.now = now;
    }

    @Override
    public Instant now() {
        return now;
    }

    public void advance(Duration duration) {
        now = now.plus(duration);
    }
}
