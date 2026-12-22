package com.harugom.backend.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "password_accounts")
class PasswordAccount {
    private static final int FAILURE_LIMIT = 5;
    private static final long LOCK_SECONDS = Duration.ofMinutes(5).toSeconds();

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", length = 36)
    private UUID userId;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "locked_until")
    private Long lockedUntil;

    protected PasswordAccount() {
    }

    PasswordAccount(UUID userId, String email, String passwordHash) {
        this.userId = userId;
        this.email = email;
        this.passwordHash = passwordHash;
    }

    UUID userId() {
        return userId;
    }

    String email() {
        return email;
    }

    String passwordHash() {
        return passwordHash;
    }

    boolean acceptsLogin(boolean matches, long now) {
        if (lockedUntil != null && now < lockedUntil) {
            return false;
        }
        if (lockedUntil != null || matches) {
            failedAttempts = 0;
            lockedUntil = null;
        }
        if (!matches && ++failedAttempts >= FAILURE_LIMIT) {
            lockedUntil = now + LOCK_SECONDS;
        }
        return matches;
    }
}
