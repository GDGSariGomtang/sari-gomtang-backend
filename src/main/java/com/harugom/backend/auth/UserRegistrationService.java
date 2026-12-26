package com.harugom.backend.auth;

import com.harugom.backend.character.BearEntity;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class UserRegistrationService {
    private final UserRepository users;
    private final EntityManager entities;

    UserRegistrationService(UserRepository users, EntityManager entities) {
        this.users = users;
        this.entities = entities;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID createUserWithBear() {
        UUID userId = users.saveAndFlush(new UserEntity()).getId();
        entities.persist(new BearEntity(UUID.randomUUID(), userId, "RAISING"));
        return userId;
    }
}
