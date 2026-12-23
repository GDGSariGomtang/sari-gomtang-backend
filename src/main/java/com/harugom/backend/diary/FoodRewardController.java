package com.harugom.backend.diary;

import com.harugom.backend.auth.CurrentUser;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class FoodRewardController {

    private final DiaryService service;
    private final CurrentUser currentUser;

    public FoodRewardController(DiaryService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/v1/food-rewards")
    public FoodRewardList listAvailableFoodRewards(
        @RequestParam("state") String state
    ) {
        if (!"AVAILABLE".equals(state)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "먹이 조회는 AVAILABLE 상태만 지원합니다."
            );
        }

        return new FoodRewardList(
            service.listAvailableRewards(currentUser.id())
        );
    }

    public record FoodRewardList(List<FoodReward> items) {
    }
}
