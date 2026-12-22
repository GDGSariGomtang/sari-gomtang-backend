package com.harugom.backend.auth;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
class AppSessions {
    private static final long ACCESS_SECONDS = Duration.ofMinutes(30).toSeconds();
    private static final long SESSION_SECONDS = Duration.ofDays(30).toSeconds();

    private final EntityManager entities;
    private final Clock clock;
    private final TransactionTemplate transaction;

    AppSessions(EntityManager entities, Clock clock, PlatformTransactionManager manager) {
        this.entities = entities;
        this.clock = clock;
        this.transaction = new TransactionTemplate(manager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    Tokens open(String userId, long now) {
        entities.createQuery("DELETE FROM AuthSessionEntity s WHERE s.userId = :userId AND s.expiresAt <= :now")
            .setParameter("userId", userId)
            .setParameter("now", now)
            .executeUpdate();
        entities.createQuery("""
                DELETE FROM AuthAccessTokenEntity a
                WHERE a.userId = :userId AND a.expiresAt <= :now AND a.sessionId IS NULL
                """)
            .setParameter("userId", userId)
            .setParameter("now", now)
            .executeUpdate();
        AuthSessionEntity session = new AuthSessionEntity(UUID.randomUUID().toString(), userId, now + SESSION_SECONDS);
        entities.persist(session);
        entities.flush();
        return issue(session, now);
    }

    Tokens refresh(String token) {
        Tokens result = transaction.execute(status -> rotate(AuthTokens.hash(token)));
        if (result == null) {
            // A replay revocation must commit before returning the same error as an unknown token.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "갱신 토큰이 유효하지 않습니다.");
        }
        return result;
    }

    @Transactional(readOnly = true)
    Optional<CurrentUser.Principal> authenticate(String digest) {
        return entities.createQuery("""
                SELECT a FROM AuthAccessTokenEntity a
                WHERE a.tokenHash = :token AND a.expiresAt > :now
                  AND (a.sessionId IS NULL OR EXISTS (
                      SELECT 1 FROM AuthSessionEntity s
                      WHERE s.id = a.sessionId AND s.userId = a.userId AND s.expiresAt > :now
                  ))
                """, AuthAccessTokenEntity.class)
            .setParameter("token", digest)
            .setParameter("now", epoch())
            .getResultList().stream()
            .map(access -> new CurrentUser.Principal(
                UUID.fromString(access.userId()), digest, access.sessionId()
            ))
            .findFirst();
    }

    @Transactional
    void revoke(CurrentUser.Principal principal) {
        if (principal.sessionId() == null) {
            entities.createQuery("DELETE FROM AuthAccessTokenEntity a WHERE a.tokenHash = :token AND a.userId = :userId")
                .setParameter("token", principal.tokenHash())
                .setParameter("userId", principal.id().toString())
                .executeUpdate();
        } else {
            deleteSession(principal.sessionId(), principal.id().toString());
        }
    }

    private Tokens rotate(String digest) {
        String sessionId = entities.createQuery("""
                SELECT r.sessionId FROM AuthRefreshTokenEntity r WHERE r.tokenHash = :token
                """, String.class)
            .setParameter("token", digest)
            .getResultList().stream()
            .findFirst()
            .orElse(null);
        if (sessionId == null) {
            return null;
        }

        // Lock the session before checking the token again or changing child rows.
        AuthSessionEntity session = entities.find(AuthSessionEntity.class, sessionId, LockModeType.PESSIMISTIC_WRITE);
        if (session == null) {
            return null;
        }
        long now = epoch();
        AuthRefreshTokenEntity refresh = entities.find(AuthRefreshTokenEntity.class, digest);
        if (refresh.used() || session.expiresAt() <= now) {
            entities.remove(session);
            return null;
        }

        refresh.consume(now);
        // Release the unique active slot before Hibernate can queue the replacement insert.
        entities.flush();
        entities.createQuery("DELETE FROM AuthAccessTokenEntity a WHERE a.sessionId = :id AND a.expiresAt <= :now")
            .setParameter("id", sessionId)
            .setParameter("now", now)
            .executeUpdate();
        return issue(session, now);
    }

    private Tokens issue(AuthSessionEntity session, long now) {
        long accessLifetime = Math.min(ACCESS_SECONDS, session.expiresAt() - now);
        String accessToken = AuthTokens.issue();
        String refreshToken = AuthTokens.issue();
        entities.persist(new AuthAccessTokenEntity(
            AuthTokens.hash(accessToken), session.userId(), session.id(), now + accessLifetime
        ));
        entities.persist(new AuthRefreshTokenEntity(AuthTokens.hash(refreshToken), session.id()));
        return new Tokens(accessToken, "Bearer", accessLifetime, refreshToken, session.expiresAt() - now);
    }

    private void deleteSession(String sessionId, String userId) {
        entities.createQuery("DELETE FROM AuthSessionEntity s WHERE s.id = :id AND s.userId = :userId")
            .setParameter("id", sessionId)
            .setParameter("userId", userId)
            .executeUpdate();
    }

    private long epoch() {
        return clock.instant().getEpochSecond();
    }

    record Tokens(String accessToken, String tokenType, long expiresIn, String refreshToken, long refreshExpiresIn) {
    }
}
