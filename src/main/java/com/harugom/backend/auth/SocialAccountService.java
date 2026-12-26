package com.harugom.backend.auth;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.UUID;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import jakarta.persistence.LockModeType;
import java.text.Normalizer;
import org.springframework.security.crypto.password.PasswordEncoder;

@Service
class SocialAccountService {
    private final SocialAccountRepository accounts;
    private final SocialTokenVerifier verifier;
    private final UserRegistrationService registrationService;
    private final AppSessions sessions;
    private final EntityManager entities;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final PasswordEncoder encoder;

    SocialAccountService(
        SocialAccountRepository accounts,
        SocialTokenVerifier verifier,
        UserRegistrationService registrationService,
        AppSessions sessions,
        EntityManager entities,
        PlatformTransactionManager manager,
        Clock clock,
        PasswordEncoder encoder
    ) {
        this.accounts = accounts;
        this.verifier = verifier;
        this.registrationService = registrationService;
        this.sessions = sessions;
        this.entities = entities;
        this.transaction = new TransactionTemplate(manager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
        this.encoder = encoder;
    }

    AppSessions.Tokens login(String provider, String credential) {
        SocialAccountEntity.Key key = verifier.verify(provider, credential)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNAUTHORIZED, "소셜 인증을 확인해 주세요."
            ));

        try {
            return transaction.execute(status -> {
                UUID userId = accounts.findById(key)
                    .map(SocialAccountEntity::userId)
                    .orElseGet(() -> register(key));

                return sessions.open(userId.toString(), clock.instant().getEpochSecond());
            });
        } catch (DataIntegrityViolationException exception) {
            // Retry after rollback if a concurrent signup created the account.
            return transaction.execute(status -> {
                SocialAccountEntity account = accounts.findById(key)
                    .orElseThrow(() -> exception);

                return sessions.open(account.userId().toString(), clock.instant().getEpochSecond());
            });
        }
    }

    void link(UUID userId, String provider, String credential, String currentPassword) {
        SocialAccountEntity.Key key = verifier.verify(provider, credential)
            .orElseThrow(SocialAccountService::verificationFailed);

        PasswordAccount original = entities.find(PasswordAccount.class, userId);
        if (original == null || currentPassword == null || currentPassword.isBlank()) {
            throw verificationFailed();
        }

        String hash = original.passwordHash();
        String password = Normalizer.normalize(currentPassword, Normalizer.Form.NFC);
        boolean matches = encoder.matches(password, hash);

        Boolean linked;

        try {
            linked = transaction.execute(status -> {
                PasswordAccount account = entities.find(PasswordAccount.class, userId);
                if (account == null) {
                    return false;
                }

                entities.refresh(account, LockModeType.PESSIMISTIC_WRITE);

                if (!hash.equals(account.passwordHash())
                    || !account.acceptsLogin(matches, clock.instant().getEpochSecond())) {
                    return false;
                }

                if (hasConflict(userId, key)) {
                    throw duplicateLink();
                }

                entities.persist(new SocialAccountEntity(
                    key.provider(), key.subjectHash(), userId
                ));
                accounts.flush();

                return true;
            });
        } catch (DataIntegrityViolationException exception) {
            if (hasConflict(userId, key)) {
                throw duplicateLink();
            }
            throw exception;
        }

        if (!Boolean.TRUE.equals(linked)) {
            throw verificationFailed();
        }
    }

    private boolean hasConflict(UUID userId, SocialAccountEntity.Key key) {
        return accounts.existsById(key)
            || accounts.existsByUserIdAndIdProvider(userId, key.provider());
    }

    private static ResponseStatusException verificationFailed() {
        return new ResponseStatusException(
            HttpStatus.FORBIDDEN, "본인 또는 공급자 인증을 확인해 주세요."
        );
    }

    private static ResponseStatusException duplicateLink() {
        return new ResponseStatusException(
            HttpStatus.CONFLICT, "이미 연결된 계정입니다."
        );
    }

    List<String> linkedProviders(UUID userId) {
        return accounts.findProvidersByUserId(userId);
    }

    private UUID register(SocialAccountEntity.Key key) {
        UUID userId = registrationService.createUserWithBear();

        entities.persist(new SocialAccountEntity(
            key.provider(), key.subjectHash(), userId
        ));
        accounts.flush();

        return userId;
    }
}
