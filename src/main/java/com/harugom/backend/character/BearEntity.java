package com.harugom.backend.character;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "characters")
public class BearEntity {
    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", length = 36, nullable = false)
    private UUID userId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 10, nullable = false)
    private String status;

    @Column(name = "active_slot")
    private Short activeSlot;

    protected BearEntity() {
    }

    public BearEntity(UUID id, UUID userId, String status) {
        this.id = id;
        this.userId = userId;
        this.status = status;
        this.activeSlot = "RAISING".equals(status) ? (short) 1 : null;
    }
}
