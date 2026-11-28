package com.jlearning.core.identity.domain;

import com.jlearning.core.shared.Entity;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** A registered account (learner or admin). Aggregate root for credentials, roles and lockout state. */
public class User extends Entity {

    public static final int MAX_FAILED_LOGINS = 5;
    public static final Duration LOCKOUT_DURATION = Duration.ofMinutes(15);

    private final Username username;
    private final EmailAddress email;
    private PasswordHash passwordHash;
    private final Set<Role> roles;
    private UserStatus status;
    private int failedLoginCount;
    private Instant lockedUntil;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant passwordChangedAt;
    /** Concurrency token used by the persistence adapter for optimistic locking. Null until first saved. */
    private final Long version;

    /** Rebuilds a user from stored state. Use {@link #register} to create a new one. */
    public User(UUID id, Username username, EmailAddress email, PasswordHash passwordHash, Set<Role> roles,
                UserStatus status, int failedLoginCount, Instant lockedUntil, Instant createdAt,
                Instant updatedAt, Instant passwordChangedAt, Long version) {
        super(id);
        this.username = Objects.requireNonNull(username, "username");
        this.email = Objects.requireNonNull(email, "email");
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        this.roles = roles == null || roles.isEmpty() ? EnumSet.noneOf(Role.class) : EnumSet.copyOf(roles);
        this.status = status == null ? UserStatus.ACTIVE : status;
        this.failedLoginCount = failedLoginCount;
        this.lockedUntil = lockedUntil;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = updatedAt == null ? createdAt : updatedAt;
        this.passwordChangedAt = passwordChangedAt == null ? createdAt : passwordChangedAt;
        this.version = version;
    }

    public static User register(UUID id, Username username, EmailAddress email, PasswordHash passwordHash,
                                Set<Role> roles, Instant now) {
        if (roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("A user needs at least one role");
        }
        return new User(id, username, email, passwordHash, roles, UserStatus.ACTIVE, 0, null, now, now, now, null);
    }

    /** True while a lockout from repeated failed logins is in effect. */
    public boolean isLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    /** Counts a failed login. The fifth failure in a row locks the account for 15 minutes. */
    public void recordFailedLogin(Instant now) {
        if (lockedUntil != null && !now.isBefore(lockedUntil)) {
            // A previous lockout has expired; start counting again.
            lockedUntil = null;
            failedLoginCount = 0;
        }
        failedLoginCount++;
        if (failedLoginCount >= MAX_FAILED_LOGINS) {
            lockedUntil = now.plus(LOCKOUT_DURATION);
            failedLoginCount = 0;
        }
        updatedAt = now;
    }

    public void recordSuccessfulLogin(Instant now) {
        failedLoginCount = 0;
        lockedUntil = null;
        updatedAt = now;
    }

    /** Sets a new password. Tokens issued before {@code passwordChangedAt} should be rejected (LRN-13). */
    public void changePassword(PasswordHash newHash, Instant now) {
        this.passwordHash = Objects.requireNonNull(newHash, "newHash");
        this.passwordChangedAt = now;
        this.failedLoginCount = 0;
        this.lockedUntil = null;
        this.updatedAt = now;
    }

    public boolean hasRole(Role role) {
        return roles.contains(role);
    }

    public Username getUsername() {
        return username;
    }

    public EmailAddress getEmail() {
        return email;
    }

    public PasswordHash getPasswordHash() {
        return passwordHash;
    }

    public Set<Role> getRoles() {
        return roles.isEmpty() ? Set.of() : Set.copyOf(roles);
    }

    public UserStatus getStatus() {
        return status;
    }

    public int getFailedLoginCount() {
        return failedLoginCount;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public Long getVersion() {
        return version;
    }
}
