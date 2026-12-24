package com.harugom.backend.character;

import com.harugom.backend.diary.DiaryRepository;
import com.harugom.backend.diary.FoodReward;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Service
class CharacterService {
    private static final int FEEDINGS_TO_HUMAN = 21;

    private final CharacterRepository characters;
    private final DiaryRepository diaries;
    private final JsonMapper json;

    CharacterService(CharacterRepository characters, DiaryRepository diaries, JsonMapper json) {
        this.characters = characters;
        this.diaries = diaries;
        this.json = json;
    }

    List<Character> list(UUID userId) {
        return characters.findAll(userId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String feed(UUID userId, UUID characterId, UUID rewardId, UUID requestId) {
        GrowthRequest request = new GrowthRequest(GrowthRequest.Action.FEED, characterId, rewardId);
        return execute(userId, requestId, request, () -> feedOnce(userId, characterId, rewardId));
    }

    private String execute(UUID userId, UUID requestId, GrowthRequest request, Supplier<?> action) {
        // Diary creation takes the same lock before assigning the active character or granting a reward.
        diaries.lockUser(userId);
        if (requestId == null) {
            return json.writeValueAsString(action.get());
        }

        Optional<GrowthRequest.Result> saved = characters.findGrowthResult(userId, requestId);
        if (saved.isPresent()) {
            GrowthRequest.Result result = saved.get();
            if (!result.request().equals(request)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "이 키로 이미 다른 육성 요청을 처리했습니다.");
            }
            return result.responseJson();
        }

        // Later feeding or hatching can change both characters returned by the original action.
        String response = json.writeValueAsString(action.get());
        characters.saveGrowthResult(userId, requestId, request, response);
        return response;
    }

    private FeedingResult feedOnce(UUID userId, UUID characterId, UUID rewardId) {
        Character character = findOwnedCharacter(userId, characterId);
        boolean available = characters.rewardAvailable(userId, rewardId).orElseThrow(
            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "먹이를 찾을 수 없습니다.")
        );
        if (character.stage() == Character.Stage.EGG || character.stage() == Character.Stage.HUMAN
                || character.feedingCount() >= FEEDINGS_TO_HUMAN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "육성 중인 곰에게만 먹이를 줄 수 있습니다.");
        }
        if (!available || !characters.useReward(userId, characterId, rewardId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용한 먹이입니다.");
        }

        Character nextCharacter = null;

        if (character.feedingCount() + 1 == FEEDINGS_TO_HUMAN) {
            if (!characters.evolve(userId, characterId)) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "진화할 수 있는 곰을 찾을 수 없습니다."
                );
            }

            UUID nextId = UUID.randomUUID();
            characters.insertNextBear(userId, nextId);
            nextCharacter = findOwnedCharacter(userId, nextId);
        }

        return new FeedingResult(
            rewardId, findOwnedCharacter(userId, characterId), nextCharacter
        );
    }

    private Character findOwnedCharacter(UUID userId, UUID characterId) {
        return characters.find(userId, characterId).orElseThrow(
            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "캐릭터를 찾을 수 없습니다.")
        );
    }

    public record FeedingResult(UUID rewardId, Character character, Character newBear) {
    }
}
