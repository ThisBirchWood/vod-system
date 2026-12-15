package com.ddf.vodsystem.user;

import java.time.Instant;

public class UsernameChangeCooldownException extends RuntimeException {
    private final Instant nextAllowedAt;

    public UsernameChangeCooldownException(Instant nextAllowedAt) {
        super("Username can be changed again after " + nextAllowedAt);
        this.nextAllowedAt = nextAllowedAt;
    }

    public Instant getNextAllowedAt() {
        return nextAllowedAt;
    }
}
