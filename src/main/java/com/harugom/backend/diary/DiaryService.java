package com.harugom.backend.diary;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DiaryService {
    private static final ZoneId DIARY_ZONE = ZoneId.of("Asia/Seoul");

    private final DiaryRepository repository;
    private final Clock clock;

    public DiaryService(DiaryRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CreatedDiary create(UUID userId, String content, DiaryCategory category, UUID requestId) {
        // Hold the user's lock through the daily reward check and insert.
        repository.lockUser(userId);
        if (requestId != null) {
            Optional<Diary> previous = repository.findCreateRequest(userId, requestId);
            if (previous.isPresent()) {
                Diary diary = previous.get();
                if (!content.equals(diary.content()) || diary.category() != category) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용된 일기 저장 키입니다.");
                }
                return new CreatedDiary(diary, repository.findRewardForDiary(userId, diary.id()).orElse(null));
            }
        }
        LocalDate diaryDate = LocalDate.now(clock.withZone(DIARY_ZONE));
        Diary diary = new Diary(UUID.randomUUID(), diaryDate, content, category);
        repository.insertDiary(userId, repository.findRaisingCharacter(userId).orElse(null), diary, requestId);

        if (repository.hasReward(userId, diaryDate)) {
            return new CreatedDiary(diary, null);
        }

        FoodReward.FoodType foodType = ThreadLocalRandom.current().nextBoolean()
            ? FoodReward.FoodType.GARLIC
            : FoodReward.FoodType.MUGWORT;
        FoodReward reward = new FoodReward(UUID.randomUUID(), foodType, category);
        repository.insertReward(userId, diary, reward);
        return new CreatedDiary(diary, reward);
    }

    @Transactional
    public boolean delete(UUID userId, UUID diaryId) {
        repository.lockUser(userId);
        return repository.deleteDiary(userId, diaryId);
    }

    @Transactional(readOnly = true)
    public List<FoodReward> listAvailableRewards(UUID userId) {
        return repository.findAvailableFoodRewards(userId);
    }

    @Transactional
    public DiaryDetail update(UUID userId, UUID diaryId,
                              String content, DiaryCategory category) {
        if (content == null && category == null) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "수정할 내용을 입력해주세요."
            );
        }

        repository.lockUser(userId);

        DiaryEntity diary = repository.findDiaryForUpdate(userId, diaryId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "일기를 찾을 수 없습니다."
            ));

        diary.update(content, category);

        return diary.toDetail();
    }

    public record CreatedDiary(Diary diary, FoodReward reward) {
    }
}
