package com.harugom.backend.diary;

import java.time.LocalDate;
import java.util.UUID;

public record DiaryDetail(
    UUID id,
    LocalDate diaryDate,
    String content,
    DiaryCategory category,
    UUID characterId
) {
}
