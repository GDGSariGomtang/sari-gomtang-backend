package com.harugom.backend.character;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "character_growth_requests")
class GrowthRequestEntity {
    @EmbeddedId
    private Key id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "request_action", length = 5, nullable = false)
    private GrowthRequest.Action action;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "character_id", length = 36, nullable = false)
    private UUID characterId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "reward_id", length = 36)
    private UUID rewardId;

    @Column(name = "response_json", length = 2000, nullable = false)
    private String responseJson;

    protected GrowthRequestEntity() {
    }

    GrowthRequestEntity(Key id, GrowthRequest request, String responseJson) {
        this.id = id;
        this.action = request.action();
        this.characterId = request.characterId();
        this.rewardId = request.rewardId();
        this.responseJson = responseJson;
    }

    GrowthRequest.Result result() {
        return new GrowthRequest.Result(new GrowthRequest(action, characterId, rewardId), responseJson);
    }

    @Embeddable
    public record Key(
        @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "user_id", length = 36) UUID userId,
        @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "request_id", length = 36) UUID requestId
    ) implements Serializable {
    }
}
