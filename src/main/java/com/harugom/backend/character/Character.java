package com.harugom.backend.character;

import com.harugom.backend.diary.DiaryCategory;
import java.util.Map;
import java.util.UUID;

public record Character(UUID id, Stage stage, int feedingCount, Map<DiaryCategory, Integer> personalityCounts) {
    public enum Stage {
        EGG, BABY_BEAR, YOUNG_BEAR, ADULT_BEAR, HALF_HUMAN, HUMAN;

        static Stage fromProgress(String status, int count) {
            return switch (status) {
                case "EGG" -> EGG;
                case "HUMAN" -> HUMAN;
                case "RAISING" -> raisingStage(count);
                default -> throw new IllegalStateException("Unknown character status: " + status);
            };
        }

        private static Stage raisingStage(int count) {
            if (count >= 15) {
                return HALF_HUMAN;
            }
            if (count >= 9) {
                return ADULT_BEAR;
            }
            if (count >= 4) {
                return YOUNG_BEAR;
            }
            return BABY_BEAR;
        }
    }
}
