package com.harugom.backend.character;

import com.harugom.backend.auth.CurrentUser;
import com.harugom.backend.web.ApiInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
class CharacterController {
    private final CharacterService characters;
    private final CurrentUser currentUser;

    CharacterController(CharacterService characters, CurrentUser currentUser) {
        this.characters = characters;
        this.currentUser = currentUser;
    }

    @GetMapping("/characters")
    public CharacterList listCharacters() {
        return new CharacterList(characters.list(currentUser.id()));
    }

    @PostMapping(value = "/characters/{characterId}/feedings", produces = MediaType.APPLICATION_JSON_VALUE)
    public String feed(
        @PathVariable("characterId") String characterId,
        @Valid @RequestBody FeedingRequest request,
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return characters.feed(
            currentUser.id(), ApiInput.uuid(characterId), ApiInput.uuid(request.rewardId()), requestId(idempotencyKey)
        );
    }

    private static UUID requestId(String value) {
        return value == null ? null : ApiInput.uuid(value);
    }

    public record CharacterList(List<Character> items) {
    }

    public record FeedingRequest(@NotBlank String rewardId) {
    }
}
