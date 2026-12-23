package com.harugom.backend.diary;

import com.harugom.backend.auth.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Repository;

@Repository
public class DiaryRepository {
    private static final String DIARY_PROJECTION = """
        SELECT new com.harugom.backend.diary.Diary(diary.id, diary.diaryDate, diary.content, diary.category)
        FROM DiaryEntity diary
        """;

    private final EntityManager entities;
    private final UserRepository users;

    public DiaryRepository(EntityManager entities, UserRepository users) {
        this.entities = entities;
        this.users = users;
    }

    public void lockUser(UUID userId) {
        users.lockById(userId).orElseThrow(() -> new EmptyResultDataAccessException(1));
    }

    public Optional<UUID> findRaisingCharacter(UUID userId) {
        return Optional.ofNullable(entities.createQuery("""
                SELECT bear.id FROM BearEntity bear WHERE bear.userId = :userId AND bear.activeSlot = 1
                """, UUID.class)
            .setParameter("userId", userId)
            .getSingleResultOrNull());
    }

    List<FoodReward> findAvailableFoodRewards(UUID userId) {
        return entities.createQuery("""
            SELECT new com.harugom.backend.diary.FoodReward(f.id, f.foodType, f.category)
            FROM FoodRewardEntity f
            WHERE f.userId = :userId AND f.fedToCharacterId IS NULL
            ORDER BY f.rewardDate, f.id
            """, FoodReward.class)
            .setParameter("userId", userId)
            .getResultList();
    }

    public void insertDiary(UUID userId, UUID characterId, Diary diary, UUID requestId) {
        entities.persist(new DiaryEntity(userId, characterId, diary, requestId));
    }

    public Optional<Diary> findCreateRequest(UUID userId, UUID requestId) {
        return Optional.ofNullable(entities.createQuery(DIARY_PROJECTION + """
                WHERE diary.userId = :userId AND diary.createRequestId = :requestId
                """, Diary.class)
            .setParameter("userId", userId)
            .setParameter("requestId", requestId)
            .getSingleResultOrNull());
    }

    public Optional<FoodReward> findRewardForDiary(UUID userId, UUID diaryId) {
        return Optional.ofNullable(entities.createQuery("""
                SELECT new com.harugom.backend.diary.FoodReward(reward.id, reward.foodType, reward.category)
                FROM FoodRewardEntity reward
                WHERE reward.userId = :userId AND reward.sourceDiaryId = :diaryId
                """, FoodReward.class)
            .setParameter("userId", userId)
            .setParameter("diaryId", diaryId)
            .getSingleResultOrNull());
    }

    public boolean hasReward(UUID userId, LocalDate rewardDate) {
        return entities.createQuery("""
                SELECT reward.id FROM FoodRewardEntity reward
                WHERE reward.userId = :userId AND reward.rewardDate = :rewardDate
                """, UUID.class)
            .setParameter("userId", userId)
            .setParameter("rewardDate", rewardDate)
            .getSingleResultOrNull() != null;
    }

    public void insertReward(UUID userId, Diary diary, FoodReward reward) {
        // The database links the reward to the new diary through a foreign key.
        entities.flush();
        entities.persist(new FoodRewardEntity(userId, diary, reward));
    }

    public Optional<Diary> findDiary(UUID userId, UUID diaryId) {
        return Optional.ofNullable(entities.createQuery(DIARY_PROJECTION + """
                WHERE diary.userId = :userId AND diary.id = :diaryId AND diary.deletedAt IS NULL
                """, Diary.class)
            .setParameter("userId", userId)
            .setParameter("diaryId", diaryId)
            .getSingleResultOrNull());
    }

    Optional<DiaryEntity> findDiaryForUpdate(UUID userId, UUID diaryId) {
        return Optional.ofNullable(entities.createQuery("""
            SELECT diary FROM DiaryEntity diary
            WHERE diary.userId = :userId
              AND diary.id = :diaryId
              AND diary.deletedAt IS NULL
            """, DiaryEntity.class)
            .setParameter("userId", userId)
            .setParameter("diaryId", diaryId)
            .getSingleResultOrNull());
    }

    public Optional<LocalDateTime> findCursor(UUID userId, LocalDate diaryDate, UUID diaryId) {
        return Optional.ofNullable(entities.createQuery("""
                SELECT diary.createdAt FROM DiaryEntity diary
                WHERE diary.userId = :userId AND diary.diaryDate = :diaryDate AND diary.id = :diaryId
                """, LocalDateTime.class)
            .setParameter("userId", userId)
            .setParameter("diaryDate", diaryDate)
            .setParameter("diaryId", diaryId)
            .getSingleResultOrNull());
    }

    public List<Diary> findDiaries(UUID userId, LocalDate diaryDate, int limit, DiaryCursor cursor) {
        String after = cursor == null ? "" : """
            AND (diary.createdAt > :createdAt OR (diary.createdAt = :createdAt AND diary.id > :cursorId))
            """;
        TypedQuery<Diary> query = entities.createQuery(DIARY_PROJECTION + """
                WHERE diary.userId = :userId AND diary.diaryDate = :diaryDate AND diary.deletedAt IS NULL
                """ + after + "ORDER BY diary.createdAt, diary.id", Diary.class)
            .setParameter("userId", userId)
            .setParameter("diaryDate", diaryDate)
            .setMaxResults(limit);
        if (cursor != null) {
            query.setParameter("createdAt", cursor.createdAt()).setParameter("cursorId", cursor.id());
        }
        return query.getResultList();
    }

    public boolean deleteDiary(UUID userId, UUID diaryId) {
        return entities.createQuery("""
                UPDATE DiaryEntity diary
                SET diary.deletedAt = LOCAL DATETIME, diary.content = NULL
                WHERE diary.userId = :userId AND diary.id = :diaryId AND diary.deletedAt IS NULL
                """)
            .setParameter("userId", userId)
            .setParameter("diaryId", diaryId)
            .executeUpdate() == 1;
    }

    public record DiaryCursor(UUID id, LocalDateTime createdAt) {
    }
}
