package com.harugom.backend.character;

import com.harugom.backend.diary.DiaryCategory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:character-api-tests;MODE=MySQL;DB_CLOSE_DELAY=-1"
)
class CharacterApiTests {
    private static final String CHARACTERS = "/api/v1/characters";
    private static final String REWARDS = "/api/v1/food-rewards";
    private static final String LOCAL_USER = "00000000-0000-4000-8000-000000000001";
    private static final String OTHER_USER = "00000000-0000-4000-8000-000000000003";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private CharacterService characterService;

    private String bearId;

    @BeforeAll
    static void prepareAuthentication(@Autowired JdbcClient jdbc) throws Exception {
        String token = "A".repeat(43);
        String tokenHash = HexFormat.of().formatHex(
            MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8))
        );

        jdbc.sql("INSERT INTO users (id) VALUES (:id)")
            .param("id", LOCAL_USER)
            .update();

        jdbc.sql("""
            INSERT INTO app_access_tokens (token_hash, user_id, expires_at)
            VALUES (:hash, :userId, :expiresAt)
            """)
            .param("hash", tokenHash)
            .param("userId", LOCAL_USER)
            .param("expiresAt", Instant.now().plusSeconds(3600).getEpochSecond())
            .update();
    }

    @BeforeEach
    void resetCharactersAndRewards() {
        jdbc.sql("DELETE FROM character_growth_requests").update();
        jdbc.sql("DELETE FROM food_rewards").update();
        jdbc.sql("DELETE FROM diaries").update();
        jdbc.sql("DELETE FROM characters").update();
        jdbc.sql("DELETE FROM users WHERE id = :id").param("id", OTHER_USER).update();
        jdbc.sql("INSERT INTO users (id) VALUES (:id)").param("id", OTHER_USER).update();
        bearId = insertCharacter(LOCAL_USER, "RAISING", 1);
    }

    @Test
    void consumesOneRewardOnceWhenFeedingsOverlap() throws Exception {
        String reward = insertReward(LOCAL_USER, 1, DiaryCategory.LOVE, null);

        List<HttpResponse<String>> results = requestTogether(() -> feed(bearId, reward), () -> feed(bearId, reward));

        assertThat(results).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(200, 409);
        JsonNode character = assertBody(get(CHARACTERS), 200).get("items").get(0);
        assertThat(character.get("feedingCount").asInt()).isEqualTo(1);
        assertThat(character.get("personalityCounts").get("LOVE").asInt()).isEqualTo(1);
        assertThat(assertBody(get(REWARDS + "?state=AVAILABLE"), 200).get("items")).isEmpty();
    }

    @Test
    void createsOneNewBearWhenTwentyFirstFeedingsOverlap() throws Exception {
        fillTwentyFeedings();
        String firstReward = insertReward(LOCAL_USER, 21, DiaryCategory.COURAGE, null);
        String secondReward = insertReward(LOCAL_USER, 22, DiaryCategory.LOVE, null);

        List<HttpResponse<String>> results = requestTogether(
            () -> feed(bearId, firstReward), () -> feed(bearId, secondReward)
        );

        assertThat(results).extracting(HttpResponse::statusCode)
            .containsExactlyInAnyOrder(200, 409);

        JsonNode response = assertBody(results.stream()
            .filter(result -> result.statusCode() == 200)
            .findFirst().orElseThrow(), 200);

        JsonNode character = response.get("character");
        assertThat(character.get("id").asString()).isEqualTo(bearId);
        assertThat(character.get("stage").asString()).isEqualTo("HUMAN");
        assertThat(character.get("feedingCount").asInt()).isEqualTo(21);

        JsonNode newBear = response.get("newBear");
        assertThat(newBear.get("id").asString()).isNotEqualTo(bearId);
        assertThat(newBear.get("stage").asString()).isEqualTo("BABY_BEAR");
        assertThat(newBear.get("feedingCount").asInt()).isZero();

        assertThat(assertBody(get(CHARACTERS), 200).get("items")).hasSize(2);
        assertThat(assertBody(get(REWARDS + "?state=AVAILABLE"), 200)
            .get("items")).hasSize(1);
    }

    @Test
    void rollsBackEvolutionIfItsReplayCannotBeSavedAndAllowsRetry() throws Exception {
        fillTwentyFeedings();
        String reward = insertReward(LOCAL_USER, 21, DiaryCategory.WISDOM, null);
        String key = UUID.randomUUID().toString();
        jdbc.sql("""
            ALTER TABLE character_growth_requests ADD CONSTRAINT test_replay_failure CHECK (request_action <> 'FEED')
            """).update();

        try {
            assertThat(feed(bearId, reward, key).statusCode()).isEqualTo(500);
        } finally {
            jdbc.sql("ALTER TABLE character_growth_requests DROP CONSTRAINT test_replay_failure").update();
        }

        JsonNode characters = assertBody(get(CHARACTERS), 200).get("items");
        assertThat(characters).hasSize(1);
        assertThat(characters.get(0).get("feedingCount").asInt()).isEqualTo(20);
        assertThat(assertBody(get(REWARDS + "?state=AVAILABLE"), 200).get("items")).hasSize(1);
        HttpResponse<String> retry = feed(bearId, reward, key);
        assertThat(assertBody(retry, 200).get("newBear")
            .get("stage").asString()).isEqualTo("BABY_BEAR");
        assertThat(feed(bearId, reward, key).body()).isEqualTo(retry.body());
    }

    private void fillTwentyFeedings() {
        for (int day = 1; day <= 20; day++) {
            insertReward(LOCAL_USER, day, DiaryCategory.SUNLIGHT, bearId);
        }
    }

    private String insertCharacter(String ownerId, String status, Integer activeSlot) {
        String id = UUID.randomUUID().toString();
        jdbc.sql("INSERT INTO characters (id, user_id, status, active_slot) VALUES (:id, :userId, :status, :slot)")
            .param("id", id)
            .param("userId", ownerId)
            .param("status", status)
            .param("slot", activeSlot, Types.SMALLINT)
            .update();
        return id;
    }

    private String insertReward(String ownerId, int day, DiaryCategory category, String fedToCharacter) {
        String diaryId = UUID.randomUUID().toString();
        String rewardId = UUID.randomUUID().toString();
        LocalDate date = LocalDate.of(2026, 11, day);
        jdbc.sql("""
                INSERT INTO diaries (id, user_id, diary_date, content, category)
                VALUES (:diaryId, :userId, :date, '일기 본문', :category)
                """)
            .param("diaryId", diaryId)
            .param("userId", ownerId)
            .param("date", date)
            .param("category", category.name())
            .update();
        jdbc.sql("""
                INSERT INTO food_rewards (id, user_id, source_diary_id, reward_date, food_type, category,
                                          fed_to_character_id, fed_at)
                VALUES (:rewardId, :userId, :diaryId, :date, :foodType, :category,
                        :fedTo, CASE WHEN :fedTo IS NULL THEN NULL ELSE CURRENT_TIMESTAMP(6) END)
                """)
            .param("rewardId", rewardId)
            .param("userId", ownerId)
            .param("diaryId", diaryId)
            .param("date", date)
            .param("foodType", day % 2 == 0 ? "MUGWORT" : "GARLIC")
            .param("category", category.name())
            .param("fedTo", fedToCharacter, Types.CHAR)
            .update();
        return rewardId;
    }

    private List<HttpResponse<String>> requestTogether(
        Callable<HttpResponse<String>> first,
        Callable<HttpResponse<String>> second
    ) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService workers = Executors.newFixedThreadPool(2)) {
            Future<HttpResponse<String>> firstResponse = workers.submit(() -> afterSignal(ready, start, first));
            Future<HttpResponse<String>> secondResponse = workers.submit(() -> afterSignal(ready, start, second));
            try {
                assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            return List.of(firstResponse.get(10, TimeUnit.SECONDS), secondResponse.get(10, TimeUnit.SECONDS));
        }
    }

    private HttpResponse<String> afterSignal(
        CountDownLatch ready,
        CountDownLatch start,
        Callable<HttpResponse<String>> request
    ) throws Exception {
        ready.countDown();
        assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
        return request.call();
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return send("GET", path, null);
    }

    private HttpResponse<String> feed(String characterId, String rewardId) throws IOException, InterruptedException {
        return feed(characterId, rewardId, null);
    }

    private HttpResponse<String> feed(String characterId, String rewardId, String key)
        throws IOException, InterruptedException {
        return send("POST", CHARACTERS + "/" + characterId + "/feedings", "{\"rewardId\":\"" + rewardId + "\"}", key);
    }

    private HttpResponse<String> hatch(String characterId) throws IOException, InterruptedException {
        return hatch(characterId, null);
    }

    private HttpResponse<String> hatch(String characterId, String key) throws IOException, InterruptedException {
        return send("POST", CHARACTERS + "/" + characterId + "/hatch", null, key);
    }

    private HttpResponse<String> send(String method, String path, String body) throws IOException, InterruptedException {
        return send(method, path, body, null);
    }

    private HttpResponse<String> send(String method, String path, String body, String key)
        throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Authorization", "Bearer " + "A".repeat(43))
            .timeout(Duration.ofSeconds(5));
        if (key != null) {
            builder.header("Idempotency-Key", key);
        }
        HttpRequest.BodyPublisher requestBody = HttpRequest.BodyPublishers.noBody();
        if (body != null) {
            builder.header("Content-Type", "application/json");
            requestBody = HttpRequest.BodyPublishers.ofString(body);
        }
        return HTTP.send(builder.method(method, requestBody).build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode assertBody(HttpResponse<String> response, int expectedStatus) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(expectedStatus);
        return JSON.readTree(response.body());
    }

    private void assertProblem(HttpResponse<String> response, int expectedStatus) {
        assertThat(assertBody(response, expectedStatus).get("status").asInt()).isEqualTo(expectedStatus);
        assertThat(response.headers().firstValue("Content-Type").orElseThrow()).startsWith("application/problem+json");
    }
}
