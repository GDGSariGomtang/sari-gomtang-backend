package com.harugom.backend.character;

import com.harugom.backend.diary.DiaryCategory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class CharacterRepository {
    private static final String SELECT_OWNED_CHARACTERS = """
        SELECT b.id AS bearId, b.status AS status, COUNT(f.id) AS feedingCount,
               SUM(CASE WHEN f.category = SUNLIGHT THEN 1 ELSE 0 END) AS sunlightCount,
               SUM(CASE WHEN f.category = MOONLIGHT THEN 1 ELSE 0 END) AS moonlightCount,
               SUM(CASE WHEN f.category = WISDOM THEN 1 ELSE 0 END) AS wisdomCount,
               SUM(CASE WHEN f.category = COURAGE THEN 1 ELSE 0 END) AS courageCount,
               SUM(CASE WHEN f.category = LOVE THEN 1 ELSE 0 END) AS loveCount
        FROM BearEntity b
        LEFT JOIN FoodRewardEntity f ON f.userId = b.userId AND f.fedToCharacterId = b.id
        WHERE b.userId = :userId
        """;

    private static final String GROUP_CHARACTERS = " GROUP BY b.id, b.status";

    private final EntityManager entities;

    CharacterRepository(EntityManager entities) {
        this.entities = entities;
    }

    List<Character> findAll(UUID userId) {
        return entities.createQuery(SELECT_OWNED_CHARACTERS + GROUP_CHARACTERS + " ORDER BY b.id", Tuple.class)
            .setParameter("userId", userId)
            .getResultList().stream().map(CharacterRepository::toCharacter).toList();
    }

    Optional<Character> find(UUID userId, UUID characterId) {
        Tuple row = entities.createQuery(
                SELECT_OWNED_CHARACTERS + " AND b.id = :characterId" + GROUP_CHARACTERS, Tuple.class
            )
            .setParameter("userId", userId)
            .setParameter("characterId", characterId)
            .getSingleResultOrNull();
        return Optional.ofNullable(row).map(CharacterRepository::toCharacter);
    }

    private static Character toCharacter(Tuple row) {
        int feedingCount = count(row, "feedingCount");
        return new Character(
            row.get("bearId", UUID.class),
            Character.Stage.fromProgress(row.get("status", String.class), feedingCount),
            feedingCount,
            Map.of(
                DiaryCategory.SUNLIGHT, count(row, "sunlightCount"),
                DiaryCategory.MOONLIGHT, count(row, "moonlightCount"),
                DiaryCategory.WISDOM, count(row, "wisdomCount"),
                DiaryCategory.COURAGE, count(row, "courageCount"),
                DiaryCategory.LOVE, count(row, "loveCount")
            )
        );
    }

    private static int count(Tuple row, String alias) {
        return Math.toIntExact(row.get(alias, Long.class));
    }

    Optional<GrowthRequest.Result> findGrowthResult(UUID userId, UUID requestId) {
        GrowthRequestEntity.Key key = new GrowthRequestEntity.Key(userId, requestId);
        return Optional.ofNullable(entities.find(GrowthRequestEntity.class, key)).map(GrowthRequestEntity::result);
    }

    void saveGrowthResult(UUID userId, UUID requestId, GrowthRequest request, String responseJson) {
        entities.persist(new GrowthRequestEntity(new GrowthRequestEntity.Key(userId, requestId), request, responseJson));
    }

    Optional<Boolean> rewardAvailable(UUID userId, UUID rewardId) {
        return Optional.ofNullable(entities.createQuery("""
                SELECT CASE WHEN f.fedToCharacterId IS NULL THEN TRUE ELSE FALSE END
                FROM FoodRewardEntity f
                WHERE f.userId = :userId AND f.id = :rewardId
                """, Boolean.class)
            .setParameter("userId", userId)
            .setParameter("rewardId", rewardId)
            .getSingleResultOrNull());
    }

    // Mutations use guarded JPQL and the post-mutation projection reads scalars instead of cached entity fields.
    boolean useReward(UUID userId, UUID characterId, UUID rewardId) {
        return entities.createQuery("""
                UPDATE FoodRewardEntity f SET f.fedToCharacterId = :characterId, f.fedAt = LOCAL DATETIME
                WHERE f.userId = :userId AND f.id = :rewardId AND f.fedToCharacterId IS NULL
                """)
            .setParameter("userId", userId)
            .setParameter("characterId", characterId)
            .setParameter("rewardId", rewardId)
            .executeUpdate() == 1;
    }

    boolean evolve(UUID userId, UUID characterId) {
        return entities.createQuery("""
                UPDATE BearEntity b SET b.status = 'HUMAN', b.activeSlot = NULL
                WHERE b.userId = :userId AND b.id = :characterId AND b.status = 'RAISING'
                """)
            .setParameter("userId", userId)
            .setParameter("characterId", characterId)
            .executeUpdate() == 1;
    }

    void insertNextBear(UUID userId, UUID characterId) {
        entities.persist(new BearEntity(characterId, userId, "RAISING"));
    }
}
