package com.harugom.backend.auth;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface PasswordAccountRepository extends JpaRepository<PasswordAccount, UUID> {
    boolean existsByEmail(String email);

    @Query("select a.passwordHash from PasswordAccount a where a.email = :email")
    Optional<String> findHashByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordAccount> findByEmail(String email);
}
