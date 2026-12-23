package com.harugom.backend.diary;

import java.util.UUID;

public record FoodReward(UUID id, FoodType foodType, DiaryCategory category) {
    public enum FoodType {
        GARLIC, MUGWORT
    }
}
