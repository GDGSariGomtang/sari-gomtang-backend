package com.harugom.backend.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "app_access_tokens")
class AuthAccessTokenEntity {
    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", length = 64)
    private String tokenHash;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "session_id", length = 36)
    private String sessionId;

    @Column(name = "expires_at", nullable = false)
    private long expiresAt;

    protected AuthAccessTokenEntity() {
    }

    AuthAccessTokenEntity(String tokenHash, String userId, String sessionId, long expiresAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.sessionId = sessionId;
        this.expiresAt = expiresAt;
    }

    String userId() {
        return userId;
    }

    String sessionId() {
        return sessionId;
    }
}
