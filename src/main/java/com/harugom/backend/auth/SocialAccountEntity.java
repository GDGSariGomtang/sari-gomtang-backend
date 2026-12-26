package com.harugom.backend.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "social_accounts")
class SocialAccountEntity {
    @EmbeddedId
    private Key id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", nullable = false, length = 36)
    private UUID userId;

    protected SocialAccountEntity() {
    }

    SocialAccountEntity(String provider, String subjectHash, UUID userId) {
        this.id = new Key(provider, subjectHash);
        this.userId = userId;
    }

    UUID userId() {
        return userId;
    }

    @Embeddable
    public record Key(
        @Column(name = "provider", length = 10)
        String provider,

        @JdbcTypeCode(SqlTypes.CHAR)
        @Column(name = "subject_hash", length = 64)
        String subjectHash
    ) implements Serializable {
    }
}
