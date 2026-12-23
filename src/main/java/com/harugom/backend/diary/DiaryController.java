package com.harugom.backend.diary;

import com.harugom.backend.auth.CurrentUser;
import com.harugom.backend.web.ApiInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping(DiaryController.PATH)
public class DiaryController {
    static final String PATH = "/api/v1/diaries";

    private final CurrentUser currentUser;
    private final DiaryService service;
    private final DiaryRepository repository;

    public DiaryController(CurrentUser currentUser, DiaryService service, DiaryRepository repository) {
        this.currentUser = currentUser;
        this.service = service;
        this.repository = repository;
    }

    @PostMapping
    public ResponseEntity<CreateDiaryResponse> create(
        @Valid @RequestBody CreateDiaryRequest request,
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        UUID requestId = idempotencyKey == null ? null : ApiInput.uuid(idempotencyKey);
        DiaryService.CreatedDiary result = service.create(currentUser.id(), request.content(), request.category(), requestId);
        Diary diary = result.diary();
        CreateDiaryResponse response = new CreateDiaryResponse(
            diary.id(), diary.diaryDate(), diary.content(), diary.category(), result.reward()
        );
        return ResponseEntity.created(URI.create(PATH + "/" + diary.id())).body(response);
    }

    public record UpdateDiaryRequest(String content, DiaryCategory category) {

        static UpdateDiaryRequest from(Map<String, Object> body) {
            if (body.isEmpty() || !Set.of("content", "category").containsAll(body.keySet())) {
                throw invalidRequest();
            }

            for (Object value : body.values()) {
                if (!(value instanceof String text) || text.isBlank()) {
                    throw invalidRequest();
                }
            }

            String content = (String) body.get("content");
            String category = (String) body.get("category");

            if (content != null && content.length() > 5000) {
                throw invalidRequest();
            }

            try {
                return new UpdateDiaryRequest(
                    content,
                    category == null ? null : DiaryCategory.valueOf(category)
                );
            } catch (IllegalArgumentException exception) {
                throw invalidRequest();
            }
        }

        private static ResponseStatusException invalidRequest() {
            return new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "올바른 수정 내용을 입력해주세요."
            );
        }
    }

    @GetMapping("/{diaryId}")
    public Diary get(@PathVariable("diaryId") String diaryId) {
        return repository.findDiary(currentUser.id(), ApiInput.uuid(diaryId))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "일기를 찾을 수 없습니다."));
    }

    @GetMapping
    public DiaryList list(
        @RequestParam("date") String date,
        @RequestParam(name = "limit", defaultValue = "50") int limit,
        @RequestParam(name = "cursor", required = false) String cursor
    ) {
        UUID userId = currentUser.id();
        LocalDate diaryDate = ApiInput.date(date);
        int pageSize = ApiInput.pageSize(limit, 100);
        DiaryRepository.DiaryCursor anchor = cursor == null ? null : resolveCursor(userId, diaryDate, cursor);
        List<Diary> items = repository.findDiaries(userId, diaryDate, pageSize + 1, anchor);
        if (items.size() <= pageSize) {
            return new DiaryList(items, null);
        }
        return new DiaryList(List.copyOf(items.subList(0, pageSize)), items.get(pageSize - 1).id());
    }

    @PatchMapping(path = "/{diaryId}", consumes = "application/json")
    public DiaryDetail update(
        @PathVariable("diaryId") String diaryId,
        @RequestBody Map<String, Object> body
    ) {
        UpdateDiaryRequest request = UpdateDiaryRequest.from(body);

        return service.update(
            currentUser.id(),
            ApiInput.uuid(diaryId),
            request.content(),
            request.category()
        );
    }

    @DeleteMapping("/{diaryId}")
    public ResponseEntity<Void> delete(@PathVariable("diaryId") String diaryId) {
        if (!service.delete(currentUser.id(), ApiInput.uuid(diaryId))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "일기를 찾을 수 없습니다.");
        }
        return ResponseEntity.noContent().build();
    }

    private DiaryRepository.DiaryCursor resolveCursor(UUID userId, LocalDate date, String cursor) {
        UUID diaryId = ApiInput.uuid(cursor);
        LocalDateTime createdAt = repository.findCursor(userId, date, diaryId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "이 날짜의 일기 커서가 유효하지 않습니다."));
        return new DiaryRepository.DiaryCursor(diaryId, createdAt);
    }

    public record CreateDiaryRequest(
        @NotBlank @Size(max = 5000) String content,
        @NotNull DiaryCategory category
    ) {
    }

    public record CreateDiaryResponse(UUID id, LocalDate diaryDate, String content, DiaryCategory category, FoodReward reward) {
    }

    public record DiaryList(List<Diary> items, UUID nextCursor) {
    }
}
