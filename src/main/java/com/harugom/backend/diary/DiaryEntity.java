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
@Table(name = "diaries")
class DiaryEntity {
    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", nullable = false, length = 36)
    private UUID userId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "character_id", length = 36)
    private UUID characterId;

    @Column(name = "diary_date", nullable = false)
    private LocalDate diaryDate;

    @Column(length = 5000)
    private String content;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private DiaryCategory category;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "create_request_id", length = 36)
    private UUID createRequestId;

    protected DiaryEntity() {
    }

    DiaryEntity(UUID userId, UUID characterId, Diary diary, UUID requestId) {
        this.id = diary.id();
        this.userId = userId;
        this.characterId = characterId;
        this.diaryDate = diary.diaryDate();
        this.content = diary.content();
        this.category = diary.category();
        this.createRequestId = requestId;
    }

    void update(String content, DiaryCategory category) {
        if (content != null) {
            this.content = content;
        }

        if (category != null) {
            this.category = category;
        }
    }

    DiaryDetail toDetail() {
        return new DiaryDetail(id, diaryDate, content, category, characterId);
    }
}
