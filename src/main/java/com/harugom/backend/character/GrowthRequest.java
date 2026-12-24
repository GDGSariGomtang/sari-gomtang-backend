package com.harugom.backend.character;

import java.util.UUID;

record GrowthRequest(Action action, UUID characterId, UUID rewardId) {
    enum Action {
        FEED, HATCH
    }

    record Result(GrowthRequest request, String responseJson) {
    }
}
