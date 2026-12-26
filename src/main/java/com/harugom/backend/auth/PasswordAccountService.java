package com.harugom.backend.auth;

import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.UUID;

@Service
class PasswordAccountService {
    private final UserRepository users;
    private final PasswordAccountRepository accounts;
    private final EntityManager entities;
    private final AppSessions sessions;
    private final PasswordEncoder encoder;
    private final String placeholderHash;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final UserRegistrationService registrationService;

    PasswordAccountService(UserRepository users, PasswordAccountRepository accounts, EntityManager entities,
                           AppSessions sessions, PasswordEncoder encoder, PlatformTransactionManager manager, Clock clock,
                           UserRegistrationService registrationService) {
        this.users = users;
        this.accounts = accounts;
        this.entities = entities;
        this.sessions = sessions;
        this.encoder = encoder;
        this.placeholderHash = encoder.encode(AuthTokens.issue());
        this.transaction = new TransactionTemplate(manager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.clock = clock;
        this.registrationService = registrationService;
    }

    Profile register(String email, String password, UUID existingUserId) {
        int length = password.codePointCount(0, password.length());
        if (length < 15 || length > 128 || password.equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이메일과 다른 15~128자 비밀번호를 입력해 주세요.");
        }
        String hash = encoder.encode(password);
        try {
            return transaction.execute(status -> {
                if (accounts.existsByEmail(email)) {
                    throw duplicateAccount();
                }
                UUID userId = existingUserId == null
                    ? registrationService.createUserWithBear()
                    : lockExistingUser(existingUserId);
                entities.persist(new PasswordAccount(userId, email, hash));
                accounts.flush();
                return new Profile(userId, email);
            });
        } catch (DataIntegrityViolationException exception) {
            // Only classify a failed concurrent insert after the entire signup has rolled back.
            if (accounts.existsByEmail(email)) {
                throw duplicateAccount();
            }
            throw exception;
        }
    }

    AppSessions.Tokens login(String email, String password) {
        // Do the expensive hash outside the transaction, including for unknown addresses.
        String originalHash = accounts.findHashByEmail(email).orElse(placeholderHash);
        boolean matches = encoder.matches(password, originalHash);
        AppSessions.Tokens tokens = transaction.execute(status -> {
            PasswordAccount account = accounts.findByEmail(email).orElse(null);
            if (account == null || !originalHash.equals(account.passwordHash())) {
                return null;
            }
            long now = clock.instant().getEpochSecond();
            if (!account.acceptsLogin(matches, now)) {
                return null;
            }
            return sessions.open(account.userId().toString(), now);
        });
        if (tokens == null) {
            // Commit the failed-attempt counter before sending a uniform authentication error.
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호를 확인해 주세요.");
        }
        return tokens;
    }

    Profile profile(UUID userId) {
        String email = accounts.findById(userId).map(PasswordAccount::email).orElse(null);
        return new Profile(userId, email);
    }

    private UUID lockExistingUser(UUID userId) {
        users.lockById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (accounts.existsById(userId)) {
            throw duplicateAccount();
        }
        return userId;
    }

    private static ResponseStatusException duplicateAccount() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "이미 등록된 이메일 또는 계정입니다.");
    }

    record Profile(UUID userId, String email) {
    }
}
