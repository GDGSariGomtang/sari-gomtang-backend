package com.harugom.backend.diary;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "food_rewards")
public class FoodRewardEntity {
    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", nullable = false, length = 36)
    private UUID userId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "source_diary_id", nullable = false, length = 36)
    private UUID sourceDiaryId;

    @Column(name = "reward_date", nullable = false)
    private LocalDate rewardDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "food_type", nullable = false, length = 10)
    private FoodReward.FoodType foodType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private DiaryCategory category;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "fed_to_character_id", length = 36)
    private UUID fedToCharacterId;

    @Column(name = "fed_at")
    private LocalDateTime fedAt;

    protected FoodRewardEntity() {
    }

    FoodRewardEntity(UUID userId, Diary diary, FoodReward reward) {
        this.id = reward.id();
        this.userId = userId;
        this.sourceDiaryId = diary.id();
        this.rewardDate = diary.diaryDate();
        this.foodType = reward.foodType();
        this.category = reward.category();
    }
}
