package com.harugom.backend.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "auth_refresh_tokens")
class AuthRefreshTokenEntity {
    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", length = 64)
    private String tokenHash;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "session_id", nullable = false, length = 36)
    private String sessionId;

    @Column(name = "used_at")
    private Long usedAt;

    @Column(name = "active_slot")
    private Short activeSlot;

    protected AuthRefreshTokenEntity() {
    }

    AuthRefreshTokenEntity(String tokenHash, String sessionId) {
        this.tokenHash = tokenHash;
        this.sessionId = sessionId;
        this.activeSlot = 1;
    }

    boolean used() {
        return usedAt != null;
    }

    void consume(long now) {
        usedAt = now;
        activeSlot = null;
    }
}
